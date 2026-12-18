package com.ycyw.chatbot.chatbot.support;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.stereotype.Service;

import com.ycyw.chatbot.chatbot.catalog.AgencyContactRepository;
import com.ycyw.chatbot.chatbot.reservation.ReservationRepository;
import com.ycyw.chatbot.chatbot.support.realtime.AgencyPresenceRegistry;
import com.ycyw.chatbot.chatbot.support.realtime.HandoffRegistry;
import com.ycyw.chatbot.chatbot.support.tools.ReservationStatusTool;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatbotOrchestrationService {

    private static final String UNRESOLVED_MARKER = "NON_RESOLU";

    /**
     * Petits modèles (ex. llama3.2:3b) hallucinant parfois un faux appel d'outil sous forme de
     * texte brut (ex. {"name": "getPickupTime", "parameters": {}}) au lieu d'utiliser le vrai
     * mécanisme de tool-calling ou de répondre NON_RESOLU. On détecte ce motif pour ne jamais
     * exposer ce JSON inventé à l'utilisateur.
     */
    private static final Pattern FAKE_TOOL_CALL_PATTERN =
            Pattern.compile("^\\s*\\{.*\"name\"\\s*:\\s*\".*\".*\"parameters\"\\s*:.*}\\s*$", Pattern.DOTALL);

    private final ChatClient chatClient;

    private final ReservationRepository reservationRepository;

    private final AgencyContactRepository agencyContactRepository;

    private final AgencyPresenceRegistry agencyPresenceRegistry;

    private final HandoffRegistry handoffRegistry;

    /**
     * Un ReservationStatusTool est recréé à chaque message, donc l'agence résolue par le tool
     * ne survivrait pas d'un message à l'autre sans ce cache : la question hors périmètre qui
     * suit la question de statut (dans un message séparé) doit pouvoir réutiliser l'agence déjà
     * résolue plus tôt dans la même conversation. En mémoire, par conversationId, cohérent avec
     * le reste de cette PoC mono-instance.
     */
    private final Map<String, UUID> resolvedAgencyByConversation = new ConcurrentHashMap<>();

    public ChatResponse handle(String conversationId, UUID accountId, String message) {
        log.debug("Handling chat message for conversationId={}, accountId={}", conversationId, accountId);
        ReservationStatusTool tool =
                new ReservationStatusTool(reservationRepository, agencyContactRepository, accountId);

        String reply = chatClient.prompt()
                .user(message)
                .tools(tool)
                .advisors(a -> a.param(MemoryAdvisor.CONVERSATION_ID, conversationId))
                .call()
                .content();

        // L'outil peut avoir résolu une agence même sur un échange par ailleurs résolu (ex. la
        // question de statut elle-même) : il faut le mémoriser avant le "early return" ci-dessous.
        if (tool.getResolvedAgencyId() != null) {
            resolvedAgencyByConversation.put(conversationId, tool.getResolvedAgencyId());
        }

        if (isUnresolved(reply)) {
            log.info("Unresolved reply for conversationId={}, returning fallback without auto-escalating",
                    conversationId);
            return new ChatResponse("Je n'ai pas d'information précise à ce sujet.", null);
        }

        return new ChatResponse(reply, null);
    }

    /**
     * Déclenchée par le client uniquement quand l'utilisateur répond "non" à la question "cette
     * réponse vous convient-elle ?" : l'escalade n'est plus automatique, elle dépend de cette
     * confirmation explicite.
     */
    public ChatResponse escalate(String conversationId, UUID accountId) {
        log.info("Escalation requested for conversationId={}", conversationId);
        UUID agencyId = resolvedAgencyByConversation.get(conversationId);
        if (agencyId != null) {
            if (agencyPresenceRegistry.isOnline(agencyId)) {
                log.info("Agency {} is online, opening live handoff for conversationId={}", agencyId, conversationId);
                handoffRegistry.open(conversationId, accountId, agencyId);
                return new ChatResponse(
                        "Je vous mets en relation avec votre agence, un conseiller va vous répondre en direct.",
                        "agency_live");
            }
            return agencyContactRepository.findById(agencyId)
                    .map(contact -> new ChatResponse(
                            "Je ne peux pas répondre à cette question. Vous pouvez contacter directement votre agence : "
                                    + contact.getEmail() + " / " + contact.getPhone(),
                            "agency_contact"))
                    .orElseGet(this::supportFallback);
        }
        log.warn("No agency resolved for conversationId={}, falling back to support", conversationId);
        return supportFallback();
    }

    private boolean isUnresolved(String reply) {
        if (reply == null) {
            return false;
        }
        if (FAKE_TOOL_CALL_PATTERN.matcher(reply.trim()).matches()) {
            return true;
        }
        String normalized = Normalizer.normalize(reply.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z]", "");
        return normalized.contains(UNRESOLVED_MARKER.replace("_", ""));
    }

    private ChatResponse supportFallback() {
        return new ChatResponse(
                "Je transmets votre demande au support client, votre conversation est conservée.",
                "support_transfer");
    }
}

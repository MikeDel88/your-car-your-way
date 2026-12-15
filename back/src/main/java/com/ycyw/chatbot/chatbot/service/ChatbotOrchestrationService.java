package com.ycyw.chatbot.chatbot.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.stereotype.Service;

import com.ycyw.chatbot.chatbot.data.AgencyContactRepository;
import com.ycyw.chatbot.chatbot.data.ReservationRepository;
import com.ycyw.chatbot.chatbot.dto.ChatResponse;
import com.ycyw.chatbot.chatbot.tools.ReservationStatusTool;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatbotOrchestrationService {

    private static final String UNRESOLVED_MARKER = "NON_RESOLU";

    private final ChatClient chatClient;

    private final ReservationRepository reservationRepository;

    private final AgencyContactRepository agencyContactRepository;

    public ChatResponse handle(String conversationId, UUID accountId, String message) {
        ReservationStatusTool tool = new ReservationStatusTool(reservationRepository, accountId);

        String reply = chatClient.prompt()
                .user(message)
                .tools(tool)
                .advisors(a -> a.param(MemoryAdvisor.CONVERSATION_ID, conversationId))
                .call()
                .content();

        if (!isUnresolved(reply)) {
            return new ChatResponse(reply, null);
        }

        UUID agencyId = tool.getResolvedAgencyId();
        if (agencyId != null) {
            return agencyContactRepository.findById(agencyId)
                    .map(contact -> new ChatResponse(
                            "Je ne peux pas répondre à cette question. Vous pouvez contacter directement votre agence : "
                                    + contact.getEmail() + " / " + contact.getPhone(),
                            "agency_contact"))
                    .orElseGet(this::supportFallback);
        }
        return supportFallback();
    }

    private boolean isUnresolved(String reply) {
        if (reply == null) {
            return false;
        }
        String normalized = Normalizer.normalize(reply.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z]", "");
        return normalized.equals(UNRESOLVED_MARKER.replace("_", ""));
    }

    private ChatResponse supportFallback() {
        return new ChatResponse(
                "Je transmets votre demande au support client, votre conversation est conservée.",
                "support_transfer");
    }
}

package com.ycyw.chatbot.chatbot.support.realtime;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import com.ycyw.chatbot.chatbot.identity.PrincipalType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Relais des messages échangés une fois la conversation basculée en direct (escalation
 * "agency_live") : vérifie seulement que l'expéditeur STOMP correspond au couple
 * accountId/agencyId enregistré pour cette conversation (cf. limites assumées : pas de
 * modération, pas de limite de débit). Chaque message est aussi persisté (handoff_message)
 * pour pouvoir être rejoué via GET /handoff/conversations/{id}/messages.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class HandoffMessagingController {

    private static final String TOPIC_PREFIX = "/topic/handoff/";

    private final HandoffRegistry handoffRegistry;
    private final HandoffChatMessageRepository handoffChatMessageRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/handoff/{conversationId}/send")
    public void send(@DestinationVariable String conversationId,
                      HandoffMessage message,
                      SimpMessageHeaderAccessor accessor) {
        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();
        if (sessionAttributes == null) {
            return;
        }
        UUID principalId = (UUID) sessionAttributes.get(JwtStompChannelInterceptor.SESSION_ATTR_PRINCIPAL_ID);
        PrincipalType principalType =
                (PrincipalType) sessionAttributes.get(JwtStompChannelInterceptor.SESSION_ATTR_PRINCIPAL_TYPE);
        if (principalId == null || principalType == null) {
            log.warn("Rejected handoff message on conversationId={}: no authenticated STOMP principal", conversationId);
            return;
        }

        HandoffSession session = handoffRegistry.find(conversationId).orElse(null);
        if (session == null) {
            log.warn("Rejected handoff message on unknown conversationId={}", conversationId);
            return;
        }

        boolean authorized = switch (principalType) {
            case CLIENT -> principalId.equals(session.accountId());
            case AGENCY -> principalId.equals(session.agencyId());
        };
        if (!authorized) {
            log.warn("Rejected handoff message on conversationId={}: principal {} ({}) not part of this session",
                    conversationId, principalId, principalType);
            return;
        }

        String author = principalType == PrincipalType.AGENCY ? "agency" : "user";

        HandoffChatMessage entity = new HandoffChatMessage();
        entity.setId(UUID.randomUUID());
        entity.setConversationId(conversationId);
        entity.setAuthor(author);
        entity.setText(message.text());
        entity.setSentAt(Instant.now());
        handoffChatMessageRepository.save(entity);

        messagingTemplate.convertAndSend(TOPIC_PREFIX + conversationId, new HandoffBroadcastMessage(author, message.text()));
    }
}

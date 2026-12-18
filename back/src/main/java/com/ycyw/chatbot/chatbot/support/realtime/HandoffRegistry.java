package com.ycyw.chatbot.chatbot.support.realtime;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * État des relais client/agence en mémoire, sur une seule instance : perdu au redémarrage,
 * pas de persistance de l'historique de la conversation en direct (cf. limites assumées).
 */
@Component
public class HandoffRegistry {

    private final Map<String, HandoffSession> sessionsByConversation = new ConcurrentHashMap<>();

    public void open(String conversationId, UUID accountId, UUID agencyId) {
        sessionsByConversation.put(conversationId, new HandoffSession(conversationId, accountId, agencyId));
    }

    public Optional<HandoffSession> find(String conversationId) {
        return Optional.ofNullable(sessionsByConversation.get(conversationId));
    }

    public List<HandoffSession> findForAgency(UUID agencyId) {
        return sessionsByConversation.values().stream()
                .filter(session -> session.agencyId().equals(agencyId))
                .toList();
    }

    public void close(String conversationId) {
        sessionsByConversation.remove(conversationId);
    }
}

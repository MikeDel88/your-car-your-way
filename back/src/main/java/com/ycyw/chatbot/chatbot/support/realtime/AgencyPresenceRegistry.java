package com.ycyw.chatbot.chatbot.support.realtime;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Présence agence en mémoire, sur une seule instance : perdue au redémarrage, pas de
 * coordination distribuée. Une agence est "en ligne" tant qu'au moins une session STOMP
 * (un onglet de tableau de bord) est active pour elle.
 */
@Component
public class AgencyPresenceRegistry {

    private final Map<UUID, Set<String>> sessionsByAgency = new ConcurrentHashMap<>();
    private final Map<String, UUID> agencyBySession = new ConcurrentHashMap<>();

    public void markOnline(UUID agencyId, String sessionId) {
        sessionsByAgency.computeIfAbsent(agencyId, id -> ConcurrentHashMap.newKeySet()).add(sessionId);
        agencyBySession.put(sessionId, agencyId);
    }

    public void markOffline(String sessionId) {
        UUID agencyId = agencyBySession.remove(sessionId);
        if (agencyId == null) {
            return;
        }
        sessionsByAgency.computeIfPresent(agencyId, (id, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }

    public boolean isOnline(UUID agencyId) {
        return sessionsByAgency.containsKey(agencyId);
    }
}

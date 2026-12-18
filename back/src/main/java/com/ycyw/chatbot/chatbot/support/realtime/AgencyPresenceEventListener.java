package com.ycyw.chatbot.chatbot.support.realtime;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import lombok.RequiredArgsConstructor;

/**
 * Le passage "en ligne" est marqué directement par {@link JwtStompChannelInterceptor} au moment
 * de la frame CONNECT (le SessionConnectedEvent ne porte pas les attributs de session qu'on y
 * aurait déposés : Spring construit la frame CONNECTED séparément, sans les reporter). Seule la
 * déconnexion est gérée ici, car elle ne nécessite que le sessionId, déjà suivi par le registre.
 */
@Component
@RequiredArgsConstructor
public class AgencyPresenceEventListener {

    private final AgencyPresenceRegistry agencyPresenceRegistry;

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        agencyPresenceRegistry.markOffline(accessor.getSessionId());
    }
}

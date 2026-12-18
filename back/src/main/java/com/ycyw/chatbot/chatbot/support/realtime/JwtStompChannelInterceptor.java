package com.ycyw.chatbot.chatbot.support.realtime;

import java.util.UUID;

import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.JwtException;

import com.ycyw.chatbot.chatbot.identity.PrincipalType;
import com.ycyw.chatbot.chatbot.identity.security.JwtService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Authentifie la frame STOMP CONNECT via le JWT envoyé comme header applicatif "Authorization"
 * (le navigateur ne peut pas poser de header sur le handshake WebSocket lui-même, stompjs le
 * transmet donc comme header STOMP). Le principal et le type résolu sont stockés dans les
 * attributs de session pour être réutilisés sans reparser le token à chaque message suivant
 * (ex. HandoffMessagingController). La présence agence, elle, est marquée ici directement : le
 * SessionConnectedEvent publié ensuite par Spring ne porte pas ces attributs de session.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtStompChannelInterceptor implements ChannelInterceptor {

    public static final String SESSION_ATTR_PRINCIPAL_ID = "principalId";
    public static final String SESSION_ATTR_PRINCIPAL_TYPE = "principalType";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final AgencyPresenceRegistry agencyPresenceRegistry;

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            String header = accessor.getFirstNativeHeader("Authorization");
            if (header != null && header.startsWith(BEARER_PREFIX)) {
                String token = header.substring(BEARER_PREFIX.length());
                try {
                    UUID id = jwtService.extractAccountId(token);
                    PrincipalType type = jwtService.extractPrincipalType(token);
                    accessor.setUser(new ChatStompPrincipal(id.toString()));
                    if (accessor.getSessionAttributes() != null) {
                        accessor.getSessionAttributes().put(SESSION_ATTR_PRINCIPAL_ID, id);
                        accessor.getSessionAttributes().put(SESSION_ATTR_PRINCIPAL_TYPE, type);
                    }
                    if (type == PrincipalType.AGENCY) {
                        agencyPresenceRegistry.markOnline(id, accessor.getSessionId());
                        log.info("Agency {} connected (sessionId={})", id, accessor.getSessionId());
                    }
                } catch (JwtException | IllegalArgumentException ex) {
                    log.warn("Invalid JWT on STOMP CONNECT: {}", ex.getMessage());
                }
            }
        }
        return message;
    }
}

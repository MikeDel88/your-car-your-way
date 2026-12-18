package com.ycyw.chatbot.chatbot.identity.security;

import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;

import com.ycyw.chatbot.chatbot.identity.PrincipalType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JwtService {

    private static final String TYPE_CLAIM = "type";

    private final JwtProperties jwtProperties;

    public String generateToken(UUID id, PrincipalType type) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProperties.expiration());
        return Jwts.builder()
                .subject(id.toString())
                .claim(TYPE_CLAIM, type.name())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key())
                .compact();
    }

    public UUID extractAccountId(String token) {
        return UUID.fromString(claims(token).getSubject());
    }

    /**
     * Pas de token existant à migrer (PoC pré-lancement) : le défaut CLIENT n'est qu'une
     * défense, pas une compatibilité ascendante à maintenir.
     */
    public PrincipalType extractPrincipalType(String token) {
        String type = claims(token).get(TYPE_CLAIM, String.class);
        return type != null ? PrincipalType.valueOf(type) : PrincipalType.CLIENT;
    }

    private Claims claims(String token) {
        return Jwts.parser()
                .verifyWith(key())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey key() {
        byte[] bytes = Decoders.BASE64.decode(jwtProperties.secret());
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}

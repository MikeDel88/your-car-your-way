package com.ycyw.chatbot.chatbot.identity.security;

import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtProperties jwtProperties;

    public String generateToken(UUID accountId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProperties.expiration());
        return Jwts.builder()
                .subject(accountId.toString())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key())
                .compact();
    }

    public UUID extractAccountId(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return UUID.fromString(claims.getSubject());
    }

    private SecretKey key() {
        byte[] bytes = Decoders.BASE64.decode(jwtProperties.secret());
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}

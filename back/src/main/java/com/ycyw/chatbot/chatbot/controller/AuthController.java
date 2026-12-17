package com.ycyw.chatbot.chatbot.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

import com.ycyw.chatbot.chatbot.data.Account;
import com.ycyw.chatbot.chatbot.data.AccountRepository;
import com.ycyw.chatbot.chatbot.dto.AuthResponse;
import com.ycyw.chatbot.chatbot.dto.LoginRequest;
import com.ycyw.chatbot.chatbot.security.JwtService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AccountRepository accountRepository;
    private final JwtService jwtService;

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        log.info("Login attempt for email={}", request.email());

        Account account = accountRepository.findByEmail(request.email())
                .orElseThrow(() -> {
                    log.warn("Login failed: no account found for email={}", request.email());
                    return new ResponseStatusException(
                            HttpStatus.UNAUTHORIZED, "No account found for this email");
                });

        String token = jwtService.generateToken(account.getId());
        log.info("Login successful for accountId={}", account.getId());
        return new AuthResponse(token, account.getId(), account.getName());
    }
}

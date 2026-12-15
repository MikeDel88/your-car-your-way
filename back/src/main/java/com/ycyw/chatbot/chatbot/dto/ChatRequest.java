package com.ycyw.chatbot.chatbot.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ChatRequest(
        @NotBlank String conversationId,
        @NotNull UUID accountId,
        @NotBlank String message
) {}

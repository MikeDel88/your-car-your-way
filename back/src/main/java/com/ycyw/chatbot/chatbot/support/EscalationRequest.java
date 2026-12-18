package com.ycyw.chatbot.chatbot.support;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record EscalationRequest(
        @NotBlank String conversationId,
        @NotNull UUID accountId
) {}

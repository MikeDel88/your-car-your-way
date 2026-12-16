package com.ycyw.chatbot.chatbot.dto;

import java.util.UUID;

public record AuthResponse(
        String token,
        UUID accountId,
        String name
) {}

package com.ycyw.chatbot.chatbot.identity;

import java.util.UUID;

public record AuthResponse(
        String token,
        UUID accountId,
        String name
) {}

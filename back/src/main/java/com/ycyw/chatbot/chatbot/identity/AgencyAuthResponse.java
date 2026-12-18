package com.ycyw.chatbot.chatbot.identity;

import java.util.UUID;

public record AgencyAuthResponse(
        String token,
        UUID agencyId,
        String agencyName
) {}

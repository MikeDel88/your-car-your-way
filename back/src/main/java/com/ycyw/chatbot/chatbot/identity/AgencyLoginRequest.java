package com.ycyw.chatbot.chatbot.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record AgencyLoginRequest(
        @NotBlank @Email String email
) {}

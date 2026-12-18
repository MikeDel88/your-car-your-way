package com.ycyw.chatbot.chatbot.support.realtime;

import java.util.UUID;

public record HandoffSession(String conversationId, UUID accountId, UUID agencyId) {
}

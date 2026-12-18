package com.ycyw.chatbot.chatbot.support.realtime;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HandoffChatMessageRepository extends JpaRepository<HandoffChatMessage, UUID> {

    List<HandoffChatMessage> findByConversationIdOrderBySentAtAsc(String conversationId);
}

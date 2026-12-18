package com.ycyw.chatbot.chatbot.support.realtime;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

import com.ycyw.chatbot.chatbot.common.AbstractEntity;

@Entity
@Table(name = "handoff_message")
@Getter
@Setter
public class HandoffChatMessage extends AbstractEntity<UUID> {

    @Column(name = "conversation_id")
    private String conversationId;

    private String author;

    private String text;

    @Column(name = "sent_at")
    private Instant sentAt;
}

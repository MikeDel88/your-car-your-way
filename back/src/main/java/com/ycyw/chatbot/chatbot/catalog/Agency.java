package com.ycyw.chatbot.chatbot.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

import com.ycyw.chatbot.chatbot.common.AbstractEntity;

@Entity
@Table(name = "agency")
@Getter
@Setter
public class Agency extends AbstractEntity<UUID> {

    private String name;
}

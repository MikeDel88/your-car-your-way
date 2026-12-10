package com.ycyw.chatbot.chatbot.data;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "agency")
@Getter
@Setter
public class Agency extends AbstractEntity<UUID> {

    private String name;
}

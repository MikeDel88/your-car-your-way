package com.ycyw.chatbot.chatbot.identity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

import com.ycyw.chatbot.chatbot.common.AbstractEntity;

@Entity
@Table(name = "account")
@Getter
@Setter
public class Account extends AbstractEntity<UUID> {

    private String name;

    private String email;
}

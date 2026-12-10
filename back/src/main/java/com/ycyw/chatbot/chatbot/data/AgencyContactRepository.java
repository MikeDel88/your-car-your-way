package com.ycyw.chatbot.chatbot.data;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AgencyContactRepository extends JpaRepository<AgencyContact, UUID> {
}

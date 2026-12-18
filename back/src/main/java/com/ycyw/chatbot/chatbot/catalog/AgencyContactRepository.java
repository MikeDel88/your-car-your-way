package com.ycyw.chatbot.chatbot.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AgencyContactRepository extends JpaRepository<AgencyContact, UUID> {

    Optional<AgencyContact> findByEmail(String email);
}

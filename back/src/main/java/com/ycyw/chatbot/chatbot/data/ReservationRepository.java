package com.ycyw.chatbot.chatbot.data;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, String> {

    List<Reservation> findByAccountId(UUID accountId);
}

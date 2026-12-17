package com.ycyw.chatbot.chatbot.reservation;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import com.ycyw.chatbot.chatbot.common.AbstractEntity;
import com.ycyw.chatbot.chatbot.identity.Account;
import com.ycyw.chatbot.chatbot.catalog.Agency;

@Entity
@Table(name = "reservation")
@Getter
@Setter
public class Reservation extends AbstractEntity<String> {

    private String status;

    @Column(name = "start_date")
    private LocalDateTime startDate;

    @Column(name = "end_date")
    private LocalDateTime endDate;

    @ManyToOne
    @JoinColumn(name = "account_id")
    private Account account;

    @ManyToOne
    @JoinColumn(name = "agency_id")
    private Agency agency;
}

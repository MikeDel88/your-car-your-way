package com.ycyw.chatbot.chatbot.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

import com.ycyw.chatbot.chatbot.common.AbstractEntity;

@Entity
@Table(name = "agency_contact")
@Getter
@Setter
public class AgencyContact extends AbstractEntity<UUID> {

    @OneToOne
    @MapsId
    @JoinColumn(name = "agency_id")
    private Agency agency;

    private String email;

    private String phone;
}

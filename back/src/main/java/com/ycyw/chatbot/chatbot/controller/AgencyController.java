package com.ycyw.chatbot.chatbot.controller;

import java.util.List;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ycyw.chatbot.chatbot.data.AgencyRepository;
import com.ycyw.chatbot.chatbot.dto.AgencyResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/agencies")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:4200")
public class AgencyController {

    private final AgencyRepository agencyRepository;

    @GetMapping
    public List<AgencyResponse> getAgencies() {
        return agencyRepository.findAll().stream()
                .map(agency -> new AgencyResponse(agency.getId(), agency.getName()))
                .toList();
    }
}

package com.ycyw.chatbot.chatbot.catalog;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/agencies")
@RequiredArgsConstructor
public class AgencyController {

    private final AgencyRepository agencyRepository;

    @GetMapping
    public List<AgencyResponse> getAgencies() {
        return agencyRepository.findAll().stream()
                .map(agency -> new AgencyResponse(agency.getId(), agency.getName()))
                .toList();
    }
}

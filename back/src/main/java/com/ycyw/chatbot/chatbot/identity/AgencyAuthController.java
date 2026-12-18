package com.ycyw.chatbot.chatbot.identity;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

import com.ycyw.chatbot.chatbot.catalog.Agency;
import com.ycyw.chatbot.chatbot.catalog.AgencyContact;
import com.ycyw.chatbot.chatbot.catalog.AgencyContactRepository;
import com.ycyw.chatbot.chatbot.identity.security.JwtService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AgencyAuthController {

    private final AgencyContactRepository agencyContactRepository;
    private final JwtService jwtService;

    @PostMapping("/agency-login")
    public AgencyAuthResponse login(@Valid @RequestBody AgencyLoginRequest request) {
        log.info("Agency login attempt for email={}", request.email());

        AgencyContact contact = agencyContactRepository.findByEmail(request.email())
                .orElseThrow(() -> {
                    log.warn("Agency login failed: no agency contact found for email={}", request.email());
                    return new ResponseStatusException(
                            HttpStatus.UNAUTHORIZED, "No agency found for this email");
                });

        Agency agency = contact.getAgency();
        String token = jwtService.generateToken(agency.getId(), PrincipalType.AGENCY);
        log.info("Agency login successful for agencyId={}", agency.getId());
        return new AgencyAuthResponse(token, agency.getId(), agency.getName());
    }
}

package com.ycyw.chatbot.chatbot.support;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/chatbot")
@RequiredArgsConstructor
public class ChatbotController {

    private final ChatbotOrchestrationService orchestrationService;

    @PostMapping("/messages")
    public ChatResponse postMessage(@Valid @RequestBody ChatRequest request) {
        log.info("Incoming chat message: conversationId={}, accountId={}",
                request.conversationId(), request.accountId());
        ChatResponse response = orchestrationService.handle(
                request.conversationId(),
                request.accountId(),
                request.message());
        log.info("Chat response for conversationId={}: escalation={}",
                request.conversationId(), response.escalation());
        return response;
    }

    @PostMapping("/escalations")
    public ChatResponse postEscalation(@Valid @RequestBody EscalationRequest request) {
        log.info("Escalation request: conversationId={}, accountId={}",
                request.conversationId(), request.accountId());
        ChatResponse response = orchestrationService.escalate(request.conversationId(), request.accountId());
        log.info("Escalation response for conversationId={}: escalation={}",
                request.conversationId(), response.escalation());
        return response;
    }
}

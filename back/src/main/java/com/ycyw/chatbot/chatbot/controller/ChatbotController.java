package com.ycyw.chatbot.chatbot.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ycyw.chatbot.chatbot.dto.ChatRequest;
import com.ycyw.chatbot.chatbot.dto.ChatResponse;
import com.ycyw.chatbot.chatbot.service.ChatbotOrchestrationService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/chatbot")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:4200")
public class ChatbotController {

    private final ChatbotOrchestrationService orchestrationService;

    @PostMapping("/messages")
    public ChatResponse postMessage(@Valid @RequestBody ChatRequest request) {
        return orchestrationService.handle(
                request.conversationId(),
                request.accountId(),
                request.message());
    }
}

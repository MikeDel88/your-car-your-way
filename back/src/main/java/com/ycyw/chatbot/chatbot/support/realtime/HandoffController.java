package com.ycyw.chatbot.chatbot.support.realtime;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.ycyw.chatbot.chatbot.identity.Account;
import com.ycyw.chatbot.chatbot.identity.AccountRepository;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/handoff")
@RequiredArgsConstructor
public class HandoffController {

    private final HandoffRegistry handoffRegistry;
    private final AccountRepository accountRepository;
    private final HandoffChatMessageRepository handoffChatMessageRepository;

    @GetMapping("/conversations")
    public List<HandoffConversationSummary> conversations(@AuthenticationPrincipal UUID agencyId) {
        return handoffRegistry.findForAgency(agencyId).stream()
                .map(session -> new HandoffConversationSummary(
                        session.conversationId(),
                        accountRepository.findById(session.accountId())
                                .map(Account::getName)
                                .orElse("Client")))
                .toList();
    }

    /**
     * Accessible au client ET à l'agence de la conversation (pas réservé à hasRole("AGENCY"),
     * cf. SecurityConfig) : l'autorisation se fait ici en comparant le principal authentifié
     * au couple accountId/agencyId de la session de relais.
     */
    @GetMapping("/conversations/{conversationId}/messages")
    public List<HandoffMessageView> messages(@PathVariable String conversationId,
                                              @AuthenticationPrincipal UUID principalId) {
        HandoffSession session = handoffRegistry.find(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown conversation"));
        boolean authorized = principalId.equals(session.accountId()) || principalId.equals(session.agencyId());
        if (!authorized) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return handoffChatMessageRepository.findByConversationIdOrderBySentAtAsc(conversationId).stream()
                .map(m -> new HandoffMessageView(m.getAuthor(), m.getText()))
                .toList();
    }
}

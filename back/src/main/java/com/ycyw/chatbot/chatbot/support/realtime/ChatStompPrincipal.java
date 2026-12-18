package com.ycyw.chatbot.chatbot.support.realtime;

import java.security.Principal;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ChatStompPrincipal implements Principal {

    private final String name;

    @Override
    public String getName() {
        return name;
    }
}

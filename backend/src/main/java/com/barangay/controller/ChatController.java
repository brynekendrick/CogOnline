package com.barangay.controller;

import com.barangay.dto.ChatRequest;
import com.barangay.dto.ChatResponse;
import com.barangay.service.AuthService;
import com.barangay.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** The "Cog" help assistant. Requires a signed-in user; never exposed anonymously. */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chat;
    private final AuthService auth;

    public ChatController(ChatService chat, AuthService auth) {
        this.chat = chat;
        this.auth = auth;
    }

    @PostMapping
    public ChatResponse ask(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody ChatRequest req) {
        auth.requireUser(authHeader);
        return new ChatResponse(chat.reply(req.message().trim()));
    }
}

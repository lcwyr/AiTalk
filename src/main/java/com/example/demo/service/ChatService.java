package com.example.demo.service;

import reactor.core.publisher.Flux;

public interface ChatService {
    String chat(Long userId, Long sessionId, String content);
    Flux<String> streamChat(Long userId, Long sessionId, String content);
}

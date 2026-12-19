package com.example.demo.service;

import reactor.core.publisher.Flux;

import java.util.List;

public interface ChatService {
    String chat(Long userId, Long sessionId, String content, List<String> images, String model);
    Flux<String> streamChat(Long userId, Long sessionId, String content, List<String> images, String model);
}

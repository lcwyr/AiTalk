package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.common.ResultCode; // 1. 引入状态码枚举
import com.example.demo.dto.request.ChatRequest;
import com.example.demo.service.ChatService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Flux;
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    public Result<Map<String, String>> chat(
            @RequestBody ChatRequest request,
            HttpServletRequest httpRequest) {

        // 获取当前登录用户 ID
        Long userId = (Long) httpRequest.getAttribute("userId");
        Long sessionId = request.getSessionId();
        String content = request.getContent();

        // 2. 使用枚举替换原来的 Result.error()
        if (userId == null) {
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        // 3. 使用枚举替换原来的 Result.error("...")
        if (sessionId == null || content == null || content.trim().isEmpty()) {
            return Result.error(ResultCode.PARAM_ERROR);
        }

        // 调用聊天业务
        String aiContent = chatService.chat(userId, sessionId, content);

        // 成功返回
        return Result.success("发送成功", Map.of("content", aiContent));
    }


    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> streamChat(
            @RequestBody ChatRequest request,
            HttpServletRequest httpRequest) {

        Long userId = (Long) httpRequest.getAttribute("userId");
        Long sessionId = request.getSessionId();
        String content = request.getContent();

        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        if (sessionId == null || content == null || content.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        return chatService.streamChat(userId, sessionId, content)
                .map(text -> ServerSentEvent.builder(text).build());
    }

}
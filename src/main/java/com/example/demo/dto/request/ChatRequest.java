package com.example.demo.dto.request;

import lombok.Data;

@Data
public class ChatRequest {

    // 当前聊天会话 ID
    private Long sessionId;

    // 用户发送的消息
    private String content;
}
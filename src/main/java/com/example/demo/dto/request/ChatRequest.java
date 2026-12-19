package com.example.demo.dto.request;

import lombok.Data;

import java.util.List;

@Data
public class ChatRequest {

    // 当前聊天会话 ID
    private Long sessionId;

    // 用户发送的消息
    private String content;

    // 附带的图片地址（先调用 /api/chat/upload 上传拿到地址）
    private List<String> images;

    // 模型 ID（可选，不传则用默认模型）
    private String model;
}
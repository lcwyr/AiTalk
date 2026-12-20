package com.example.demo.service;

import com.example.demo.entity.ChatMessage;

import java.util.List;

public interface ChatMessageService {
    // 根据会话 ID 获取聊天消息，limit 为最多返回的条数（只取最近的）
    List<ChatMessage> getMessages(Long userId, Long sessionId, Integer limit);

}

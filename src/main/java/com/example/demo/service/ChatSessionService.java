
package com.example.demo.service;

import com.example.demo.entity.ChatSession;

import java.util.List;

public interface ChatSessionService {

    // 创建聊天会话
    ChatSession createSession(Long userId);

    // 查询指定用户的所有聊天会话
    List<ChatSession> getUserSessions(Long userId);
    // 更新会话标题
    void updateSessionTitle(Long userId, Long sessionId, String title);

    // 删除会话及其全部消息
    void deleteSession(Long userId, Long sessionId);
}

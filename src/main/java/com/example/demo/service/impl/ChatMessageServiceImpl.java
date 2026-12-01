
package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatMessageService;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChatMessageServiceImpl implements ChatMessageService {

    private final ChatMessageMapper chatMessageMapper;

    private final ChatSessionMapper chatSessionMapper;

    public ChatMessageServiceImpl(
            ChatMessageMapper chatMessageMapper,
            ChatSessionMapper chatSessionMapper) {

        this.chatMessageMapper = chatMessageMapper;
        this.chatSessionMapper = chatSessionMapper;
    }

    @Override
    public List<ChatMessage> getMessages(Long userId, Long sessionId) {

        // 1. 验证会话是否属于当前用户
        LambdaQueryWrapper<ChatSession> sessionWrapper =
                new LambdaQueryWrapper<>();

        sessionWrapper.eq(ChatSession::getId, sessionId);
        sessionWrapper.eq(ChatSession::getUserId, userId);

        ChatSession session =
                chatSessionMapper.selectOne(sessionWrapper);

        if (session == null) {
            throw new RuntimeException("会话不存在或无权访问");
        }

        // 2. 查询当前会话的全部消息
        LambdaQueryWrapper<ChatMessage> messageWrapper =
                new LambdaQueryWrapper<>();

        messageWrapper.eq(ChatMessage::getSessionId, sessionId);

        // 按消息创建时间升序排列
        messageWrapper.orderByAsc(ChatMessage::getCreatedAt);
        messageWrapper.orderByAsc(ChatMessage::getId);

        return chatMessageMapper.selectList(messageWrapper);
    }
}

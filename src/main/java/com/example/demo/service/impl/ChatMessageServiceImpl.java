
package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatMessageService;

import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
public class ChatMessageServiceImpl implements ChatMessageService {

    /** 不传 limit 时默认返回最近 100 条 */
    private static final int DEFAULT_LIMIT = 100;

    /** 单次最多返回 300 条，避免一次拉太多 */
    private static final int MAX_LIMIT = 300;

    private final ChatMessageMapper chatMessageMapper;

    private final ChatSessionMapper chatSessionMapper;

    public ChatMessageServiceImpl(
            ChatMessageMapper chatMessageMapper,
            ChatSessionMapper chatSessionMapper) {

        this.chatMessageMapper = chatMessageMapper;
        this.chatSessionMapper = chatSessionMapper;
    }

    @Override
    public List<ChatMessage> getMessages(Long userId, Long sessionId, Integer limit) {

        // 1. 验证会话是否属于当前用户
        LambdaQueryWrapper<ChatSession> sessionWrapper =
                new LambdaQueryWrapper<>();

        sessionWrapper.eq(ChatSession::getId, sessionId);
        sessionWrapper.eq(ChatSession::getUserId, userId);

        ChatSession session =
                chatSessionMapper.selectOne(sessionWrapper);

        if (session == null) {
            throw new IllegalArgumentException("会话不存在或无权访问");
        }

        int size = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        // 2. 先倒序取最近 size 条，再翻转成从旧到新的对话顺序
        LambdaQueryWrapper<ChatMessage> messageWrapper =
                new LambdaQueryWrapper<>();

        messageWrapper.eq(ChatMessage::getSessionId, sessionId);
        messageWrapper.orderByDesc(ChatMessage::getId);
        messageWrapper.last("LIMIT " + size);

        List<ChatMessage> messages = chatMessageMapper.selectList(messageWrapper);
        Collections.reverse(messages);

        return messages;
    }
}

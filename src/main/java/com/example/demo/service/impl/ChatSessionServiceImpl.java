
package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatSessionService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ChatSessionServiceImpl implements ChatSessionService {

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;

    // 构造方法注入 Mapper
    public ChatSessionServiceImpl(ChatSessionMapper chatSessionMapper,
            ChatMessageMapper chatMessageMapper) {
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
    }

    // 创建聊天会话
    @Override
    public ChatSession createSession(Long userId) {

        ChatSession session = new ChatSession();

        // 设置所属用户
        session.setUserId(userId);

        // 设置默认标题
        session.setTitle("新对话");

        // 设置创建时间
        session.setCreatedAt(LocalDateTime.now());

        // 设置更新时间
        session.setUpdatedAt(LocalDateTime.now());

        // 保存到数据库
        chatSessionMapper.insert(session);

        // 返回创建好的会话
        return session;
    }

    // 查询用户的所有聊天会话
    @Override
    public List<ChatSession> getUserSessions(Long userId) {

        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<>();

        // 查询属于当前用户的会话
        wrapper.eq(ChatSession::getUserId, userId);

        // 按更新时间倒序排列
        wrapper.orderByDesc(ChatSession::getUpdatedAt);

        return chatSessionMapper.selectList(wrapper);
    }

    // 更新会话标题
    @Override
    public void updateSessionTitle(Long userId, Long sessionId, String title) {

        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<>();

        // 必须同时匹配会话 ID 和用户 ID
        wrapper.eq(ChatSession::getId, sessionId);
        wrapper.eq(ChatSession::getUserId, userId);

        ChatSession session = chatSessionMapper.selectOne(wrapper);

        if (session == null) {
            throw new RuntimeException("会话不存在或无权访问");
        }

        // 修改标题
        session.setTitle(title);

        // 更新会话时间
        session.setUpdatedAt(LocalDateTime.now());

        // 保存修改
        chatSessionMapper.updateById(session);
    }

    // 删除会话及其消息，只能删自己的会话
    @Override
    public void deleteSession(Long userId, Long sessionId) {

        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<>();

        wrapper.eq(ChatSession::getId, sessionId);
        wrapper.eq(ChatSession::getUserId, userId);

        ChatSession session = chatSessionMapper.selectOne(wrapper);

        if (session == null) {
            throw new IllegalArgumentException("会话不存在或无权访问");
        }

        // 先删消息，避免留下孤儿数据
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId));

        chatSessionMapper.deleteById(sessionId);
    }
}

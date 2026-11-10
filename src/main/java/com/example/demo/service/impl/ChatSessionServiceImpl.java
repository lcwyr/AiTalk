
package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatSessionService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ChatSessionServiceImpl implements ChatSessionService {

    private final ChatSessionMapper chatSessionMapper;

    // 构造方法注入 Mapper
    public ChatSessionServiceImpl(ChatSessionMapper chatSessionMapper) {
        this.chatSessionMapper = chatSessionMapper;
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

        LambdaQueryWrapper<ChatSession> wrapper =
                new LambdaQueryWrapper<>();

        // 查询属于当前用户的会话
        wrapper.eq(ChatSession::getUserId, userId);

        // 按更新时间倒序排列
        wrapper.orderByDesc(ChatSession::getUpdatedAt);

        return chatSessionMapper.selectList(wrapper);
    }
}

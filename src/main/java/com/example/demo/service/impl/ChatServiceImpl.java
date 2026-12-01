package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;


import java.time.LocalDateTime;

@Service
public class ChatServiceImpl implements ChatService {

    private final ChatClient chatClient;
    private final ChatMessageMapper chatMessageMapper;

    private final ChatSessionMapper chatSessionMapper;

    // 注入 ChatClient.Builder
    public ChatServiceImpl(ChatClient.Builder builder,ChatMessageMapper chatMessageMapper,
                           ChatSessionMapper chatSessionMapper) {
        this.chatClient = builder.build();
        this.chatMessageMapper = chatMessageMapper;
        this.chatSessionMapper = chatSessionMapper;
    }

    @Override
    @Transactional
    public String chat(Long userId, Long sessionId, String content) {

        // 调用 AI 模型，等待完整回答
        // 1. 查询会话，验证会话是否属于当前用户
        LambdaQueryWrapper<ChatSession> wrapper =
                new LambdaQueryWrapper<>();

        wrapper.eq(ChatSession::getId, sessionId);
        wrapper.eq(ChatSession::getUserId, userId);

        ChatSession session =
                chatSessionMapper.selectOne(wrapper);

        if (session == null) {
            throw new RuntimeException("会话不存在或无权访问");
        }
        // 如果是第一次聊天，就使用第一条消息作为标题
        if ("新对话".equals(session.getTitle())) {

            String title = content.trim();

            // 最多保留 20 个 Unicode 字符
            int count = title.codePointCount(0, title.length());

            if (count > 20) {
                int endIndex = title.offsetByCodePoints(0, 20);
                title = title.substring(0, endIndex) + "…";
            }

            chatSessionMapper.update(
                    null,
                    new LambdaUpdateWrapper<ChatSession>()
                            .eq(ChatSession::getId, sessionId)
                            .eq(ChatSession::getUserId, userId)
                            .set(ChatSession::getTitle, title)
                            .set(ChatSession::getUpdatedAt, LocalDateTime.now())
            );

            session.setTitle(title);
        }
        // 2. 创建用户消息对象
        ChatMessage userMessage = new ChatMessage();

        userMessage.setSessionId(sessionId);
        userMessage.setRole("user");
        userMessage.setContent(content);
        userMessage.setCreatedAt(LocalDateTime.now());

        // 3. 保存用户消息
        chatMessageMapper.insert(userMessage);

        // 4. 调用 AI 模型
        String response = chatClient.prompt()
                .user(content)
                .call()
                .content();

        // 5. 创建 AI 消息对象
        ChatMessage aiMessage = new ChatMessage();

        aiMessage.setSessionId(sessionId);
        aiMessage.setRole("assistant");
        aiMessage.setContent(response);
        aiMessage.setCreatedAt(LocalDateTime.now());

        // 6. 保存 AI 消息
        chatMessageMapper.insert(aiMessage);

        // 7. 更新会话更新时间
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(session);

        // 8. 返回 AI 回答

        return response;
    }


    @Override
    public Flux<String> streamChat(Long userId, Long sessionId, String content) {

        // 1. 查询会话，验证会话是否属于当前用户
        LambdaQueryWrapper<ChatSession> wrapper =
                new LambdaQueryWrapper<>();

        wrapper.eq(ChatSession::getId, sessionId);
        wrapper.eq(ChatSession::getUserId, userId);

        ChatSession session = chatSessionMapper.selectOne(wrapper);

        if (session == null) {
            throw new RuntimeException("会话不存在或无权访问");
        }

        // 2. 如果是第一次聊天，使用第一条消息作为会话标题
        if ("新对话".equals(session.getTitle())) {

            String title = content.trim();

            // 最多保留 20 个 Unicode 字符
            int count = title.codePointCount(0, title.length());

            if (count > 20) {
                int endIndex = title.offsetByCodePoints(0, 20);
                title = title.substring(0, endIndex) + "…";
            }

            chatSessionMapper.update(
                    null,
                    new LambdaUpdateWrapper<ChatSession>()
                            .eq(ChatSession::getId, sessionId)
                            .eq(ChatSession::getUserId, userId)
                            .set(ChatSession::getTitle, title)
                            .set(ChatSession::getUpdatedAt, LocalDateTime.now())
            );

            session.setTitle(title);
        }

        // 3. 创建用户消息
        ChatMessage userMessage = new ChatMessage();

        userMessage.setSessionId(sessionId);
        userMessage.setRole("user");
        userMessage.setContent(content);
        userMessage.setCreatedAt(LocalDateTime.now());

        // 4. 先保存用户消息
        chatMessageMapper.insert(userMessage);

        // 5. 用于累积 AI 的完整回答
        StringBuilder fullResponse = new StringBuilder();

        // 6. 调用 AI，获取流式回答
        return chatClient.prompt()
                .user(content)
                .stream()
                .content()

                // 每收到一段文本，就累积起来
                .doOnNext(fullResponse::append)

                // AI 完成回答后，保存完整回答
                .doOnComplete(() -> {

                    ChatMessage aiMessage = new ChatMessage();

                    aiMessage.setSessionId(sessionId);
                    aiMessage.setRole("assistant");
                    aiMessage.setContent(fullResponse.toString());
                    aiMessage.setCreatedAt(LocalDateTime.now());

                    // 保存 AI 消息
                    chatMessageMapper.insert(aiMessage);

                    // 更新会话更新时间
                    session.setUpdatedAt(LocalDateTime.now());
                    chatSessionMapper.updateById(session);
                });
    }


}
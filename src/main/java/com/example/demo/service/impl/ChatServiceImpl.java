package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatService;
import com.example.demo.service.MemoryService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class ChatServiceImpl implements ChatService {

    /** 短期记忆保留最近多少条历史消息（不含当前刚发出的这条） */
    private static final int SHORT_TERM_HISTORY_LIMIT = 10;

    private final ChatClient chatClient;
    private final ChatMessageMapper chatMessageMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final MemoryService memoryService;

    public ChatServiceImpl(
            ChatClient.Builder builder,
            ChatMessageMapper chatMessageMapper,
            ChatSessionMapper chatSessionMapper,
            MemoryService memoryService
    ) {
        this.chatClient = builder.build();
        this.chatMessageMapper = chatMessageMapper;
        this.chatSessionMapper = chatSessionMapper;
        this.memoryService = memoryService;
    }

    @Override
    @Transactional
    public String chat(Long userId, Long sessionId, String content) {
        ChatSession session = validateAndUpdateTitle(userId, sessionId, content);

        // 1. 保存当前用户消息
        ChatMessage userMessage = new ChatMessage();
        userMessage.setSessionId(sessionId);
        userMessage.setRole("user");
        userMessage.setContent(content);
        userMessage.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(userMessage);

        // 2. 构建包含【长期记忆 + 短期历史 + 当前提问】的消息列表
        List<Message> messages = buildPromptMessages(userId, sessionId, userMessage.getId(), content);

        // 3. 调用模型
        String response = chatClient.prompt()
                .messages(messages)
                .call()
                .content();

        // 4. 保存 AI 回复并更新会话时间
        saveAssistantReplyAndTouchSession(session, response);

        return response;
    }

    @Override
    public Flux<String> streamChat(Long userId, Long sessionId, String content) {
        ChatSession session = validateAndUpdateTitle(userId, sessionId, content);

        // 1. 保存当前用户消息
        ChatMessage userMessage = new ChatMessage();
        userMessage.setSessionId(sessionId);
        userMessage.setRole("user");
        userMessage.setContent(content);
        userMessage.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(userMessage);

        // 2. 构建包含【长期记忆 + 短期历史 + 当前提问】的消息列表
        List<Message> messages = buildPromptMessages(userId, sessionId, userMessage.getId(), content);

        // 3. 流式调用并累积完整回复，结束后落库
        StringBuilder fullResponse = new StringBuilder();

        return chatClient.prompt()
                .messages(messages)
                .stream()
                .content()
                .doOnNext(fullResponse::append)
                .doOnComplete(() -> saveAssistantReplyAndTouchSession(session, fullResponse.toString()));
    }

    /**
     * 校验会话归属，并在首轮对话时更新会话标题
     */
    private ChatSession validateAndUpdateTitle(Long userId, Long sessionId, String content) {
        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ChatSession::getId, sessionId)
                .eq(ChatSession::getUserId, userId);

        ChatSession session = chatSessionMapper.selectOne(wrapper);
        if (session == null) {
            throw new RuntimeException("会话不存在或无权访问");
        }

        if ("新对话".equals(session.getTitle())) {
            String title = content.trim();
            int count = title.codePointCount(0, title.length());
            if (count > 20) {
                int endIndex = title.offsetByCodePoints(0, 20);
                title = title.substring(0, endIndex) + "…";
            }

            LocalDateTime now = LocalDateTime.now();
            chatSessionMapper.update(
                    null,
                    new LambdaUpdateWrapper<ChatSession>()
                            .eq(ChatSession::getId, sessionId)
                            .eq(ChatSession::getUserId, userId)
                            .set(ChatSession::getTitle, title)
                            .set(ChatSession::getUpdatedAt, now)
            );
            session.setTitle(title);
            session.setUpdatedAt(now);
        }

        return session;
    }

    /**
     * 组装 System（长期记忆） + 短期历史消息 + 当前用户消息
     */
    private List<Message> buildPromptMessages(
            Long userId,
            Long sessionId,
            Long currentUserMessageId,
            String currentContent
    ) {
        List<Message> messages = new ArrayList<>();

        // A. 检索向量库长期记忆
        List<Document> memories = memoryService.searchMemory(String.valueOf(userId), currentContent);
        StringBuilder memoryText = new StringBuilder();
        if (memories != null && !memories.isEmpty()) {
            for (Document doc : memories) {
                memoryText.append("- ").append(doc.getText()).append("\n");
            }
        }

        String systemPrompt = """
                你是一个有帮助的 AI 助手。
                以下是与当前用户相关的长期记忆（仅在确实相关时参考，不要强行套用或编造）：
                %s
                请结合当前会话上下文准确回答用户问题。
                """.formatted(memoryText.length() == 0 ? "（暂无相关长期记忆）" : memoryText.toString());

        messages.add(new SystemMessage(systemPrompt));

        // B. 查询当前会话的短期历史消息（排除刚插入的当前消息）
        LambdaQueryWrapper<ChatMessage> historyWrapper = new LambdaQueryWrapper<>();
        historyWrapper.eq(ChatMessage::getSessionId, sessionId);
        if (currentUserMessageId != null) {
            historyWrapper.ne(ChatMessage::getId, currentUserMessageId);
        }
        historyWrapper.orderByDesc(ChatMessage::getId)
                .last("LIMIT " + SHORT_TERM_HISTORY_LIMIT);

        List<ChatMessage> recentMessages = chatMessageMapper.selectList(historyWrapper);
        Collections.reverse(recentMessages); // 恢复为从旧到新的对话顺序

        for (ChatMessage msg : recentMessages) {
            if ("user".equalsIgnoreCase(msg.getRole())) {
                messages.add(new UserMessage(msg.getContent()));
            } else if ("assistant".equalsIgnoreCase(msg.getRole())) {
                messages.add(new AssistantMessage(msg.getContent()));
            }
        }

        // C. 追加当前用户提问
        messages.add(new UserMessage(currentContent));

        return messages;
    }

    /**
     * 保存 AI 回复并刷新会话更新时间
     */
    private void saveAssistantReplyAndTouchSession(ChatSession session, String replyContent) {
        ChatMessage aiMessage = new ChatMessage();
        aiMessage.setSessionId(session.getId());
        aiMessage.setRole("assistant");
        aiMessage.setContent(replyContent);
        aiMessage.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(aiMessage);

        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(session);
    }
}
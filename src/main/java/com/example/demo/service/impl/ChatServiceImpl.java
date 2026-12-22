package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.demo.config.AiProperties;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.service.ChatService;
import com.example.demo.service.MemoryService;
import com.example.demo.utils.ImageStorage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.content.Media;
import org.springframework.ai.document.Document;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ChatServiceImpl implements ChatService {

    /** 短期记忆保留最近多少条历史消息（不含当前刚发出的这条） */
    private static final int SHORT_TERM_HISTORY_LIMIT = 10;

    /** 模型调用失败时给前端展示的兜底提示 */
    private static final String CHAT_FAILED_HINT = "【回复生成失败，请稍后重试】";

    /** 单条消息最多允许携带的图片数量 */
    private static final int MAX_IMAGE_COUNT = 4;

    /** 只发图片不写文字时，使用这句作为提示词 */
    private static final String DEFAULT_IMAGE_PROMPT = "请描述这张图片的内容。";

    /** 长期记忆检索/历史查询的超时上限（毫秒），超时即降级，避免拖慢首字 */
    private static final long MEMORY_SEARCH_TIMEOUT_MS = 1500;

    private static final Logger log = LoggerFactory.getLogger(ChatServiceImpl.class);

    private final ChatClient chatClient;
    private final ChatMessageMapper chatMessageMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final MemoryService memoryService;
    private final AiProperties aiProperties;
    private final ImageStorage imageStorage;
    private final SyncMcpToolCallbackProvider toolCallbackProvider;
    private final McpToolEnhancer mcpToolEnhancer;

    public ChatServiceImpl(
            ChatClient.Builder builder,
            ChatMessageMapper chatMessageMapper,
            ChatSessionMapper chatSessionMapper,
            MemoryService memoryService,
            AiProperties aiProperties,
            ImageStorage imageStorage,
            SyncMcpToolCallbackProvider toolCallbackProvider,
            McpToolEnhancer mcpToolEnhancer) {
        this.chatClient = builder.build();
        this.chatMessageMapper = chatMessageMapper;
        this.chatSessionMapper = chatSessionMapper;
        this.memoryService = memoryService;
        this.aiProperties = aiProperties;
        this.imageStorage = imageStorage;
        this.toolCallbackProvider = toolCallbackProvider;
        this.mcpToolEnhancer = mcpToolEnhancer;
    }

    @Override
    public String chat(Long userId, Long sessionId, String content, List<String> images, String model) {
        List<String> imageUrls = normalizeImages(images);
        String promptText = normalizeContent(content, imageUrls);
        ChatSession session = validateAndUpdateTitle(userId, sessionId, promptText);
        // 带图片时自动改用视觉模型，不需要用户手动切换
        String resolvedModel = resolveModelForImages(imageUrls, aiProperties.resolveModel(model));
        boolean visionModel = isVisionModel(resolvedModel);
        validateImagesAvailable(imageUrls);

        // 1. 保存当前用户消息
        ChatMessage userMessage = new ChatMessage();
        userMessage.setSessionId(sessionId);
        userMessage.setRole("user");
        userMessage.setContent(promptText);
        userMessage.setImages(imageUrls);
        userMessage.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(userMessage);

        // 2. 构建包含【长期记忆 + 短期历史 + 当前提问】的消息列表
        List<Message> messages = buildPromptMessages(
                userId, sessionId, userMessage.getId(), promptText, imageUrls, visionModel, resolvedModel);

        // 3. 调用模型（动态指定模型）
        // 注意：这里不再包在数据库事务里，否则模型超时/报错会把用户消息一起回滚掉
        String response;
        try {
            response = buildRequestSpec(messages, resolvedModel)
                    .call()
                    .content();
        } catch (Exception e) {
            log.error("模型调用失败，sessionId={}, model={}", sessionId, resolvedModel, e);
            throw new RuntimeException("AI 回复生成失败，请稍后重试", e);
        }

        // 4. 保存 AI 回复并更新会话时间
        saveAssistantReplyAndTouchSession(userId, session, promptText, response);

        return response;
    }

    @Override
    public Flux<String> streamChat(Long userId, Long sessionId, String content, List<String> images, String model) {
        List<String> imageUrls = normalizeImages(images);
        String promptText = normalizeContent(content, imageUrls);
        ChatSession session = validateAndUpdateTitle(userId, sessionId, promptText);
        // 带图片时自动改用视觉模型，不需要用户手动切换
        String resolvedModel = resolveModelForImages(imageUrls, aiProperties.resolveModel(model));
        boolean visionModel = isVisionModel(resolvedModel);
        validateImagesAvailable(imageUrls);

        // 1. 保存当前用户消息
        ChatMessage userMessage = new ChatMessage();
        userMessage.setSessionId(sessionId);
        userMessage.setRole("user");
        userMessage.setContent(promptText);
        userMessage.setImages(imageUrls);
        userMessage.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(userMessage);

        // 2. 构建包含【长期记忆 + 短期历史 + 当前提问】的消息列表
        List<Message> messages = buildPromptMessages(
                userId, sessionId, userMessage.getId(), promptText, imageUrls, visionModel, resolvedModel);

        // 3. 流式调用并累积完整回复，结束后落库
        StringBuilder fullResponse = new StringBuilder();
        // 完成/取消/出错都只落库一次
        AtomicBoolean saved = new AtomicBoolean(false);

        return buildRequestSpec(messages, resolvedModel)
                .stream()
                .content()
                .doOnNext(fullResponse::append)
                .doOnComplete(() -> {
                    if (saved.compareAndSet(false, true)) {
                        saveAssistantReplyAndTouchSession(
                                userId, session, promptText, fullResponse.toString());
                    }
                })
                // 用户中途关闭页面时也把已生成的部分保存下来
                .doOnCancel(() -> {
                    if (!fullResponse.isEmpty() && saved.compareAndSet(false, true)) {
                        saveAssistantReplyAndTouchSession(
                                userId, session, promptText, fullResponse.toString());
                    }
                })
                .onErrorResume(e -> {
                    log.error("流式对话失败，sessionId={}, model={}", sessionId, resolvedModel, e);
                    // 已经生成的部分也要落库，避免用户白等一场
                    if (!fullResponse.isEmpty() && saved.compareAndSet(false, true)) {
                        saveAssistantReplyAndTouchSession(userId, session, promptText, fullResponse.toString());
                    }
                    // 流式响应头早已发出，无法再改 HTTP 状态码，只能在流内推一段提示文本
                    return Flux.just(CHAT_FAILED_HINT);
                });
    }

    /**
     * 构建请求规格：动态指定模型，并按模型能力决定是否挂载 MCP 工具回调。
     * 不支持工具调用的模型（如推理/翻译/视觉）不挂载，避免请求报错。
     */
    private ChatClient.ChatClientRequestSpec buildRequestSpec(List<Message> messages, String resolvedModel) {
        boolean toolsEnabled = aiProperties.supportsTools(resolvedModel);
        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder().model(resolvedModel);
        if (toolsEnabled) {
            // 工具调用场景降低温度至 0.0，避免小模型输出损坏的 JSON 或异常前缀 token
            optionsBuilder.temperature(0.0);
        }
        ChatClient.ChatClientRequestSpec spec = chatClient.prompt()
                .messages(messages)
                .options(optionsBuilder);
        if (toolsEnabled) {
            ToolCallback[] rawCallbacks = toolCallbackProvider.getToolCallbacks();
            ToolCallback[] safeCallbacks = mcpToolEnhancer.wrap(rawCallbacks);
            log.info("模型 {} 挂载 MCP 工具：{} 个（temperature=0.0）", resolvedModel, safeCallbacks.length);
            spec.toolCallbacks(safeCallbacks);
        }
        return spec;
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
                            .set(ChatSession::getUpdatedAt, now));
            session.setTitle(title);
            session.setUpdatedAt(now);
        }

        return session;
    }

    /**
     * 组装 System（系统提示 + 当前模型身份 + 长期记忆） + 短期历史消息 + 当前用户消息
     */
    private List<Message> buildPromptMessages(
            Long userId,
            Long sessionId,
            Long currentUserMessageId,
            String currentContent,
            List<String> currentImages,
            boolean visionModel,
            String resolvedModel) {
        List<Message> messages = new ArrayList<>();

        // A. 长期记忆检索（含远程 embedding）与 C. 短期历史查询互不依赖，并行执行以缩短首字延迟。
        //    给记忆检索加超时保护：向量库/embedding 慢或不可用时降级为"无记忆"，绝不拖垮对话。
        CompletableFuture<List<Document>> memoriesFuture = CompletableFuture.supplyAsync(
                () -> memoryService.searchMemory(String.valueOf(userId), currentContent));
        CompletableFuture<List<ChatMessage>> historyFuture = CompletableFuture.supplyAsync(
                () -> queryRecentMessages(sessionId, currentUserMessageId));

        List<Document> memories;
        try {
            memories = memoriesFuture.get(MEMORY_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            log.warn("长期记忆检索超时（>{}ms），本次降级为无记忆", MEMORY_SEARCH_TIMEOUT_MS);
            memoriesFuture.cancel(true);
            memories = null;
        } catch (Exception e) {
            log.warn("长期记忆检索失败，本次降级为无记忆：{}", e.getMessage());
            memories = null;
        }

        StringBuilder memoryText = new StringBuilder();
        if (memories != null && !memories.isEmpty()) {
            for (Document doc : memories) {
                memoryText.append("- ").append(doc.getText()).append("\n");
            }
        }

        // B. 从配置读取系统提示词，拼入长期记忆
        String basePrompt = aiProperties.getSystemPrompt();
        if (basePrompt == null || basePrompt.isBlank()) {
            basePrompt = "你是一个有帮助的 AI 助手。";
        }

        // 系统当前时间：由后端服务器时钟提供，是可信事实，注入给模型避免其凭训练数据编造"当前时间"
        LocalDateTime now = LocalDateTime.now();
        String currentTime = now
                .format(DateTimeFormatter.ofPattern("yyyy年M月d日 EEEE HH:mm", Locale.CHINESE));
        String searchDate = now
                .format(DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINESE));

        String systemPrompt = basePrompt + "\n\n" +
                "【当前时间】" + currentTime + "（由系统时钟实时提供，可信，无需联网搜索即可回答当前日期、星期、时刻）。" +
                "涉及当前时间的问题必须以此为准，不得使用训练数据中的任何日期，也不得编造时间。" +
                "联网搜索新闻、要闻、赛事等日期敏感信息时可包含 \"" + searchDate + "\"，天气、股价、文档等实时查询无需强加完整日期。" +
                "摘要中缺少直接数据时，必须使用 fetch_page 读取相关链接正文或改用 research。\n" +
                "【身份设定】你当前使用的模型是 " + resolvedModel + "。" +
                "历史对话里出现的其他模型名称（例如通义千问、GPT）都是之前使用过的模型或错误信息，一律不得沿用；" +
                "无论上文如何表述，被问及身份时都必须回答 " + resolvedModel + "。\n" +
                "以下是与当前用户相关的长期记忆（若与当前问题相关，必须严格采用其中的事实回答，不要猜测或编造）：\n" +
                (memoryText.length() == 0 ? "（暂无相关长期记忆）" : memoryText.toString()) + "\n" +
                "请结合当前会话上下文准确回答用户问题。";

        messages.add(new SystemMessage(systemPrompt));

        // C. 使用并行查询得到的短期历史消息（排除刚插入的当前消息）
        List<ChatMessage> recentMessages;
        try {
            recentMessages = historyFuture.get(MEMORY_SEARCH_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.warn("短期历史查询失败，本次不带历史：{}", e.getMessage());
            recentMessages = new ArrayList<>();
        }
        Collections.reverse(recentMessages); // 恢复为从旧到新的对话顺序

        // 整轮请求携带的图片总数受限，优先保留最新的历史图片
        Map<Long, List<String>> historyImages = new HashMap<>();
        int imageBudget = MAX_IMAGE_COUNT - currentImages.size();
        for (int i = recentMessages.size() - 1; i >= 0 && imageBudget > 0; i--) {
            ChatMessage msg = recentMessages.get(i);
            List<String> msgImages = msg.getImages();
            if (!"user".equalsIgnoreCase(msg.getRole()) || msgImages == null || msgImages.isEmpty()) {
                continue;
            }
            List<String> attached = msgImages.subList(0, Math.min(imageBudget, msgImages.size()));
            historyImages.put(msg.getId(), attached);
            imageBudget -= attached.size();
        }

        for (ChatMessage msg : recentMessages) {
            if ("user".equalsIgnoreCase(msg.getRole())) {
                messages.add(buildUserMessage(msg.getContent(), historyImages.get(msg.getId()), visionModel));
            } else if ("assistant".equalsIgnoreCase(msg.getRole())) {
                messages.add(new AssistantMessage(msg.getContent()));
            }
        }

        // D. 追加当前用户提问（视觉模型会同时带上图片）
        messages.add(buildUserMessage(currentContent, currentImages, visionModel));

        return messages;
    }

    /**
     * 查询当前会话的短期历史消息（排除刚插入的当前消息）。
     * 抽成独立方法以便在并行任务中调用。
     */
    private List<ChatMessage> queryRecentMessages(Long sessionId, Long currentUserMessageId) {
        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ChatMessage::getSessionId, sessionId);
        if (currentUserMessageId != null) {
            wrapper.ne(ChatMessage::getId, currentUserMessageId);
        }
        wrapper.orderByDesc(ChatMessage::getId)
                .last("LIMIT " + SHORT_TERM_HISTORY_LIMIT);
        return chatMessageMapper.selectList(wrapper);
    }

    /**
     * 组装用户消息：视觉模型会把图片作为 Media 一起传给模型，普通模型只看文字
     */
    private UserMessage buildUserMessage(String text, List<String> imageUrls, boolean visionModel) {
        String safeText = text == null ? "" : text;

        if (!visionModel || imageUrls == null || imageUrls.isEmpty()) {
            return new UserMessage(safeText);
        }

        List<Media> mediaList = new ArrayList<>();
        for (String url : imageUrls) {
            try {
                byte[] bytes = imageStorage.read(url);
                mediaList.add(Media.builder()
                        .mimeType(ImageStorage.mimeTypeOf(url))
                        .data(bytes)
                        .build());
            } catch (Exception e) {
                // 单张图片读不到不影响整轮对话，跳过并在日志里留痕
                log.warn("读取图片失败，url={}", url, e);
            }
        }

        if (mediaList.isEmpty()) {
            return new UserMessage(safeText);
        }
        return UserMessage.builder().text(safeText).media(mediaList).build();
    }

    /**
     * 清洗前端传来的图片地址，同时限制数量，避免一次带太多图片
     */
    private List<String> normalizeImages(List<String> images) {
        if (images == null || images.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> imageUrls = new ArrayList<>();
        for (String url : images) {
            if (url == null || url.isBlank()) {
                continue;
            }
            imageUrls.add(url.trim());
        }

        if (imageUrls.size() > MAX_IMAGE_COUNT) {
            throw new IllegalArgumentException("一次最多发送 " + MAX_IMAGE_COUNT + " 张图片");
        }
        return imageUrls;
    }

    /**
     * 只发图片不写文字时给一个默认提示词
     */
    private String normalizeContent(String content, List<String> imageUrls) {
        String text = content == null ? "" : content.trim();
        if (!text.isEmpty()) {
            return text;
        }
        if (!imageUrls.isEmpty()) {
            return DEFAULT_IMAGE_PROMPT;
        }
        throw new IllegalArgumentException("消息内容不能为空");
    }

    /**
     * 本次请求携带的图片必须真实存在，否则模型会凭空“看图说话”
     */
    private void validateImagesAvailable(List<String> imageUrls) {
        for (String url : imageUrls) {
            if (!imageStorage.exists(url)) {
                throw new IllegalArgumentException("图片已失效，请重新上传后再发送");
            }
        }
    }

    /**
     * 消息里带图片时自动使用视觉模型；没有配置视觉模型则给出明确提示
     */
    private String resolveModelForImages(List<String> imageUrls, String resolvedModel) {
        if (imageUrls.isEmpty() || isVisionModel(resolvedModel)) {
            return resolvedModel;
        }

        String visionModel = aiProperties.findFirstVisionModel();
        if (visionModel == null) {
            throw new IllegalArgumentException("当前没有可用的视觉模型，无法处理图片");
        }

        log.info("检测到图片，模型自动切换：{} -> {}", resolvedModel, visionModel);
        return visionModel;
    }

    /**
     * 判断模型是否支持图片
     */
    private boolean isVisionModel(String modelId) {
        AiProperties.ModelInfo modelInfo = aiProperties.findModel(modelId);
        return modelInfo != null && "vision".equalsIgnoreCase(modelInfo.getType());
    }

    /**
     * 保存 AI 回复、刷新会话更新时间，并把这一轮问答写入长期记忆
     */
    private void saveAssistantReplyAndTouchSession(
            Long userId, ChatSession session, String userContent, String replyContent) {
        ChatMessage aiMessage = new ChatMessage();
        aiMessage.setSessionId(session.getId());
        aiMessage.setRole("assistant");
        aiMessage.setContent(replyContent);
        aiMessage.setCreatedAt(LocalDateTime.now());
        chatMessageMapper.insert(aiMessage);

        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(session);

        // 向量化写入较慢，放到后台线程，避免拖慢流式响应收尾
        CompletableFuture.runAsync(() -> saveConversationMemory(
                userId, session.getId(), aiMessage.getId(), userContent));
    }

    /**
     * 把用户提供的信息写入向量库，供后续对话做语义检索；失败不影响正常对话。
     * 只存用户原话，不存模型回答，避免把模型编错的内容当成记忆反复强化。
     */
    private void saveConversationMemory(Long userId, Long sessionId, Long assistantMessageId,
            String userContent) {
        String text = userContent == null ? "" : userContent.trim();
        if (text.length() < 10) {
            return;
        }

        try {
            memoryService.saveMemory(
                    String.valueOf(userId),
                    text,
                    "conversation",
                    "session" + sessionId + "-message" + assistantMessageId,
                    String.valueOf(sessionId),
                    1);
        } catch (Exception e) {
            log.warn("写入长期记忆失败，userId={}, sessionId={}", userId, sessionId, e);
        }
    }
}

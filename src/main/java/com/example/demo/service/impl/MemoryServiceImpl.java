package com.example.demo.service.impl;

import com.example.demo.service.MemoryService;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder; // 新增导入
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MemoryServiceImpl implements MemoryService {

    private final VectorStore vectorStore;

    public MemoryServiceImpl(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public void saveMemory(
            String userId,
            String content,
            String memoryType,
            String memoryKey,
            String sourceSessionId,
            int importance
    ) {
        // 1. 根据用户ID、类型、Key生成固定ID（这个逻辑不变）
        String memoryId = UUID.nameUUIDFromBytes(
                (userId + "|" + memoryType + "|" + memoryKey)
                        .getBytes(StandardCharsets.UTF_8)
        ).toString();

        // 2. 【核心修改】查询是否已存在该记忆，以决定 createdAt
        String createdAt = LocalDateTime.now().toString(); // 默认当前时间（适用于新增）

        // 使用 Spring AI 的过滤器构建器，按 ID 精确查找
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        List<Document> existingDocs = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(content) // 查询文本随便给一个，因为我们主要靠 filter 过滤
                        .topK(1)
                        .filterExpression(b.eq("id", memoryId).build()) // 按 ID 过滤
                        .build()
        );

        // 如果查到了，说明是更新操作，复用旧的 createdAt
        if (existingDocs != null && !existingDocs.isEmpty()) {
            Object oldCreatedAt = existingDocs.get(0).getMetadata().get("createdAt");
            if (oldCreatedAt != null) {
                createdAt = oldCreatedAt.toString();
            }
        }

        // 3. 创建记忆的元数据
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("userId", userId);
        metadata.put("memoryType", memoryType);
        metadata.put("importance", importance);
        metadata.put("createdAt", createdAt); // 【修改点】使用上面判断好的 createdAt
        metadata.put("updatedAt", LocalDateTime.now().toString()); // 每次更新都刷新
        metadata.put("memoryKey", memoryKey);

        if (sourceSessionId != null) {
            metadata.put("sourceSessionId", sourceSessionId);
        }

        // 4. 标准化记忆内容
        String normalizedContent = content.trim().replaceAll("\\s+", " ");

        // 5. 创建记忆文档并保存（覆盖写入）
        Document document = Document.builder()
                .id(memoryId)
                .text(normalizedContent)
                .metadata(metadata)
                .build();

        vectorStore.add(List.of(document));
    }

    @Override
    public List<Document> searchMemoryByKey(
            String userId,
            String memoryType,
            String memoryKey
    ) {
        SearchRequest request = SearchRequest.builder()
                .query(memoryKey)
                .topK(1)
                .filterExpression(
                        "userId == '" + userId +
                                "' && memoryType == '" + memoryType +
                                "' && memoryKey == '" + memoryKey + "'"
                )
                .build();

        return vectorStore.similaritySearch(request);
    }
    @Override
    public List<Document> searchMemory(String userId, String query) {
        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(5)
                // bge-m3 下同一事实的不同问法相似度通常在 0.6 左右，阈值过高会漏掉相关记忆
                .similarityThreshold(0.60)
                .filterExpression("userId == '" + userId + "'")
                .build();

        return vectorStore.similaritySearch(request);
    }
}
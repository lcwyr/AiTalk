package com.example.demo.service.impl;

import com.example.demo.service.MemoryService;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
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
            String sourceSessionId,
            int importance
    ) {

        // 1. 创建记忆的元数据
        Map<String, Object> metadata = new HashMap<>();

        metadata.put("userId", userId);
        metadata.put("memoryType", memoryType);
        metadata.put("importance", importance);
        metadata.put("createdAt", LocalDateTime.now().toString());
        metadata.put("updatedAt", LocalDateTime.now().toString());

        if (sourceSessionId != null) {
            metadata.put("sourceSessionId", sourceSessionId);
        }

        // 2. 标准化记忆内容
        String normalizedContent = content.trim()
                .replaceAll("\\s+", " ");

        // 3. 根据用户ID和记忆内容生成固定ID
        String memoryId = UUID.nameUUIDFromBytes(
                (userId + "|" + normalizedContent)
                        .getBytes(StandardCharsets.UTF_8)
        ).toString();

        // 4. 创建记忆文档
        Document document = Document.builder()
                .id(memoryId)
                .text(content)
                .metadata(metadata)
                .build();
        // 3. 保存到 Qdrant
        vectorStore.add(List.of(document));
    }
    @Override
    public List<Document> searchMemory(String userId, String query) {

        // 1. 创建检索请求
        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(5)
                .filterExpression("userId == '" + userId + "'")
                .build();

        // 2. 执行向量相似度检索
        return vectorStore.similaritySearch(request);
    }
}
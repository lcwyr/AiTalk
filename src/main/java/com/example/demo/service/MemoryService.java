package com.example.demo.service;

import org.springframework.ai.document.Document;

import java.util.List;

public interface MemoryService {

    /**
     * 保存一条长期记忆
     */
    void saveMemory(
            String userId,
            String content,
            String memoryType,
            String memoryKey,
            String sourceSessionId,
            int importance
    );
    /**
     * 根据问题检索相关长期记忆
     */
    List<Document> searchMemoryByKey(
            String userId,
            String memoryType,
            String memoryKey
    );

    // 根据用户问题语义检索相关记忆
    List<Document> searchMemory(
            String userId,
            String query
    );
}
//package com.example.demo;   // ← 改成你真实的包名，不是 com.example.demo
//
//import org.junit.jupiter.api.Test;
//import org.springframework.ai.embedding.EmbeddingModel;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.boot.test.context.SpringBootTest;
//
//import java.util.Arrays;
//
//@SpringBootTest
//class EmbeddingModelTest {
//
//    @Autowired
//    private EmbeddingModel embeddingModel;
//
//    @Test
//    void testEmbedding() {
//        float[] vector = embeddingModel.embed(
//                "我正在开发一个名为 AiTalk 的 AI 聊天应用。"
//        );
//
//        System.out.println("向量维度：" + vector.length);
//        System.out.println("向量前5个值：" +
//                Arrays.toString(Arrays.copyOf(vector, Math.min(5, vector.length))));
//    }
//}
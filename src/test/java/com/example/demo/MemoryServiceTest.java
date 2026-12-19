//package com.example.demo;
//
//import com.example.demo.service.MemoryService;
//import org.junit.jupiter.api.Test;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.boot.test.context.SpringBootTest;
//import org.springframework.ai.document.Document;
//
//import java.util.List;
//
//@SpringBootTest
//public class MemoryServiceTest {
//
//    @Autowired
//    private MemoryService memoryService;
//
//    @Test
//    public void testSaveMemory() {
//
//        memoryService.saveMemory(
//                "1",
//                "用户正在开发一个名为 AiTalk 的 AI 聊天应用，后端使用 Spring Boot，前端使用 Vue。",
//                "PROJECT",
//                "aitalk_project",
//                "1",
//                5
//        );
//
//        System.out.println("记忆保存调用完成！");
//    }
//    @Test
//    public void testSearchMemory() {
//
//        List<Document> memories = memoryService.searchMemory(
//                "1",
//                "我最近在开发什么项目？"
//        );
//
//        System.out.println("检索到的记忆数量：" + memories.size());
//
//        for (Document document : memories) {
//            System.out.println("记忆内容：" + document.getText());
//            System.out.println("元数据：" + document.getMetadata());
//        }
//    }
//    @Test
//
//    public void testDuplicateMemory() {
//
//        String content = "用户正在开发 AiTalk 项目，后端使用 Spring Boot。";
//
//        // 第一次保存
//        memoryService.saveMemory(
//                "1", content, "PROJECT", "aitalk_tech_stack", "1", 5
//        );
//
//        // 第二次保存相同内容
//        memoryService.saveMemory(
//                "1", content, "PROJECT", "aitalk_tech_stack", "1", 5
//        );
//
//        System.out.println("重复保存测试完成！");
//    }
//
//    @Test
//    public void testUpdateMemory() {
//
//        String memoryKey = "aitalk_update_test";
//
//        // 第一次保存：旧记忆
//        memoryService.saveMemory(
//                "1",
//                "AiTalk 项目后端使用 Spring Boot。",
//                "PROJECT",
//                memoryKey,
//                "1",
//                5
//        );
//
//        System.out.println("第一次保存完成！");
//
//        // 第二次保存：更新记忆
//        memoryService.saveMemory(
//                "1",
//                "AiTalk 项目后端使用 Spring Boot 和 MyBatis-Plus。",
//                "PROJECT",
//                memoryKey,
//                "1",
//                5
//        );
//
//        System.out.println("第二次保存完成！");
//
//        // 检索更新后的记忆
//        List<Document> memories = memoryService.searchMemory(
//                "1",
//                "AiTalk 项目目前使用什么后端技术？"
//        );
//
//        for (Document document : memories) {
//            System.out.println("记忆内容：" + document.getText());
//            System.out.println("元数据：" + document.getMetadata());
//        }
//    }
//}
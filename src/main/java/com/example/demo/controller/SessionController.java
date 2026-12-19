
package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.entity.ChatSession;
import com.example.demo.service.ChatSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final ChatSessionService chatSessionService;

    // 构造方法注入 Service
    public SessionController(ChatSessionService chatSessionService) {
        this.chatSessionService = chatSessionService;
    }

    // 创建聊天会话
    @PostMapping
    public Result<ChatSession> createSession(
            HttpServletRequest request) {

        // 从拦截器中获取当前用户ID
        Long userId = (Long) request.getAttribute("userId");

        // 调用 Service 创建会话
        ChatSession session =
                chatSessionService.createSession(userId);

        return Result.success("创建会话成功", session);
    }

    // 查询当前用户的所有聊天会话
    @GetMapping
    public Result<List<ChatSession>> getUserSessions(
            HttpServletRequest request) {

        // 获取当前用户ID
        Long userId = (Long) request.getAttribute("userId");

        // 查询当前用户的会话列表
        List<ChatSession> sessions =
                chatSessionService.getUserSessions(userId);

        return Result.success("查询成功", sessions);
    }

    // 删除会话（连同会话内的所有消息）
    @DeleteMapping("/{id}")
    public Result<Void> deleteSession(
            @PathVariable("id") Long id,
            HttpServletRequest request) {

        Long userId = (Long) request.getAttribute("userId");

        chatSessionService.deleteSession(userId, id);

        return Result.success("删除成功", null);
    }

}

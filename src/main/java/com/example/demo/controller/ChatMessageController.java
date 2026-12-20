
package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.common.ResultCode;
import com.example.demo.entity.ChatMessage;
import com.example.demo.service.ChatMessageService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/messages")
public class ChatMessageController {

    private final ChatMessageService chatMessageService;

    public ChatMessageController(ChatMessageService chatMessageService) {
        this.chatMessageService = chatMessageService;
    }

    // 根据会话 ID 获取历史消息（只返回最近的 limit 条，默认 100 条）
    @GetMapping("/{sessionId}")
    public Result<List<ChatMessage>> getMessages(
            @PathVariable Long sessionId,
            @RequestParam(value = "limit", required = false) Integer limit,
            HttpServletRequest request) {

        Long userId = (Long) request.getAttribute("userId");

        if (userId == null) {
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        List<ChatMessage> messages =
                chatMessageService.getMessages(userId, sessionId, limit);

        return Result.success("获取历史消息成功", messages);
    }
}

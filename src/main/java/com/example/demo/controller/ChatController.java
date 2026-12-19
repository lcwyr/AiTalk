package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.common.ResultCode;
import com.example.demo.config.AiProperties;
import com.example.demo.dto.request.ChatRequest;
import com.example.demo.service.ChatService;
import com.example.demo.utils.ImageStorage;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    /** 单条消息的文本长度上限，避免超长内容直接打到模型 */
    private static final int MAX_CONTENT_LENGTH = 4000;

    private final ChatService chatService;
    private final AiProperties aiProperties;
    private final ImageStorage imageStorage;

    public ChatController(ChatService chatService, AiProperties aiProperties, ImageStorage imageStorage) {
        this.chatService = chatService;
        this.aiProperties = aiProperties;
        this.imageStorage = imageStorage;
    }

    /**
     * 上传聊天图片，返回可直接访问的相对地址（/uploads/...）
     */
    @PostMapping("/upload")
    public Result<Map<String, String>> upload(
            @RequestParam(value = "file", required = false) MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "请选择要上传的图片");
        }

        try {
            String url = imageStorage.save(file);
            return Result.success("上传成功", Map.of("url", url));
        } catch (IllegalArgumentException e) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), e.getMessage());
        } catch (IOException e) {
            log.error("图片上传失败", e);
            return Result.error(ResultCode.SERVER_ERROR.getCode(), "图片上传失败，请稍后重试");
        }
    }

    /**
     * 返回可选模型列表 + 默认模型，前端用来渲染模型选择器
     */
    @GetMapping("/models")
    public Result<Map<String, Object>> models() {
        List<AiProperties.ModelInfo> models = aiProperties.getModels();
        String defaultModel = aiProperties.getDefaultModel();
        return Result.success("获取模型列表成功", Map.of(
                "models", models != null ? models : List.of(),
                "defaultModel", defaultModel != null ? defaultModel : ""));
    }

    @PostMapping
    public Result<Map<String, String>> chat(
            @RequestBody ChatRequest request,
            HttpServletRequest httpRequest) {

        Long userId = (Long) httpRequest.getAttribute("userId");
        Long sessionId = request.getSessionId();
        String content = request.getContent();
        List<String> images = request.getImages();
        String model = request.getModel();

        if (userId == null) {
            return Result.error(ResultCode.UNAUTHORIZED);
        }

        // 只发图片不写文字也是合法的提问
        boolean hasImages = images != null && !images.isEmpty();
        if (sessionId == null || (!hasImages && (content == null || content.trim().isEmpty()))) {
            return Result.error(ResultCode.PARAM_ERROR);
        }

        if (content != null && content.length() > MAX_CONTENT_LENGTH) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(),
                    "消息内容不能超过 " + MAX_CONTENT_LENGTH + " 字");
        }

        String aiContent;
        try {
            aiContent = chatService.chat(userId, sessionId, content, images, model);
        } catch (IllegalArgumentException e) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("AI 对话失败，userId={}, sessionId={}", userId, sessionId, e);
            return Result.error(ResultCode.SERVER_ERROR.getCode(), "AI 回复生成失败，请稍后重试");
        }

        return Result.success("发送成功", Map.of("content", aiContent));
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> streamChat(
            @RequestBody ChatRequest request,
            HttpServletRequest httpRequest) {

        Long userId = (Long) httpRequest.getAttribute("userId");
        Long sessionId = request.getSessionId();
        String content = request.getContent();
        List<String> images = request.getImages();
        String model = request.getModel();

        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        boolean hasImages = images != null && !images.isEmpty();
        if (sessionId == null || (!hasImages && (content == null || content.trim().isEmpty()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        if (content != null && content.length() > MAX_CONTENT_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "消息内容不能超过 " + MAX_CONTENT_LENGTH + " 字");
        }

        try {
            return chatService.streamChat(userId, sessionId, content, images, model)
                    .map(text -> ServerSentEvent.builder(text).build());
        } catch (IllegalArgumentException e) {
            // 例如模型不支持图片，在流开始前就给出明确的 400 提示
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

}

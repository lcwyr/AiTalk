package com.example.demo.controller;

import com.example.demo.config.AiProperties;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * MCP 挂载状态诊断端点：用于排查联网搜索工具是否成功加载。
 * 访问 GET /api/diagnostics/mcp（需携带 JWT）。
 */
@RestController
@RequestMapping("/api/diagnostics")
public class McpDiagnosticsController {

    private final SyncMcpToolCallbackProvider toolCallbackProvider;
    private final AiProperties aiProperties;

    public McpDiagnosticsController(SyncMcpToolCallbackProvider toolCallbackProvider,
                                    AiProperties aiProperties) {
        this.toolCallbackProvider = toolCallbackProvider;
        this.aiProperties = aiProperties;
    }

    @GetMapping("/mcp")
    public Map<String, Object> diagnostics() {
        List<String> toolNames;
        try {
            ToolCallback[] callbacks = toolCallbackProvider.getToolCallbacks();
            toolNames = Arrays.stream(callbacks)
                    .map(ToolCallback::getToolDefinition)
                    .map(def -> def.name())
                    .toList();
        } catch (Exception e) {
            toolNames = List.of("ERROR: " + e.getClass().getSimpleName() + " - " + e.getMessage());
        }

        Map<String, Object> modelSwitches = new java.util.LinkedHashMap<>();
        if (aiProperties.getModels() != null) {
            for (AiProperties.ModelInfo m : aiProperties.getModels()) {
                modelSwitches.put(m.getId(), m.isSupportsTools());
            }
        }

        return Map.of(
                "toolCount", toolNames.size(),
                "toolNames", toolNames,
                "defaultModel", aiProperties.getDefaultModel(),
                "defaultModelSupportsTools", aiProperties.supportsTools(aiProperties.getDefaultModel()),
                "modelSwitches", modelSwitches
        );
    }
}

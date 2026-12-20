package com.example.demo.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    /** 默认模型 ID */
    private String defaultModel;

    /** 系统提示词 */
    private String systemPrompt;

    /** 可选模型列表 */
    private List<ModelInfo> models;

    @Data
    public static class ModelInfo {
        /** 模型 ID（传给 OpenAI API 的值） */
        private String id;

        /** 前端显示名称 */
        private String label;

        /** 模型类型：text / reasoning / translate / vision / ocr */
        private String type;

        /** 模型描述 */
        private String description;

        /** 是否支持工具调用（MCP / Function Calling） */
        private boolean supportsTools;
    }

    /**
     * 根据模型 ID 查找模型信息，找不到返回 null
     */
    public ModelInfo findModel(String modelId) {
        if (models == null || modelId == null) {
            return null;
        }
        return models.stream()
                .filter(m -> modelId.equals(m.getId()))
                .findFirst()
                .orElse(null);
    }

    /**
     * 校验模型 ID 是否合法，不合法则返回默认模型
     */
    public String resolveModel(String modelId) {
        if (modelId == null || modelId.isBlank()) {
            return defaultModel;
        }
        if (findModel(modelId) != null) {
            return modelId;
        }
        return defaultModel;
    }

    /**
     * 判断模型是否支持工具调用（MCP / Function Calling）
     */
    public boolean supportsTools(String modelId) {
        ModelInfo info = findModel(modelId);
        return info != null && info.isSupportsTools();
    }

    /**
     * 找到配置里的第一个视觉模型，用于用户发图片但当前模型不支持图片时自动切换
     */
    public String findFirstVisionModel() {
        if (models == null) {
            return null;
        }
        return models.stream()
                .filter(m -> "vision".equalsIgnoreCase(m.getType()))
                .map(ModelInfo::getId)
                .findFirst()
                .orElse(null);
    }
}

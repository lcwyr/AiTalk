package com.example.demo.config;

import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * MCP 工具白名单：只放行联网搜索相关工具，避免模型误用其他能力。
 */
@Configuration
public class McpToolFilterConfig {

    private static final Set<String> ALLOWED_TOOLS = Set.of(
            "ai_search",
            "research"
    );

    @Bean
    public McpToolFilter mcpToolFilter() {
        return (connectionInfo, tool) -> ALLOWED_TOOLS.contains(tool.name());
    }
}

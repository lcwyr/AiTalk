package com.example.demo.config;

import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * MCP 工具白名单：只放行联网搜索相关工具，避免模型误用其他能力。
 * 注意：工具名必须与 ai-search-mcp 实际暴露的一致（search / fetch_page / research / status），
 * 写错名字会导致工具被全部过滤，模型只能凭训练数据回答。
 * fetch_page 已在调用层（ChatServiceImpl）增加 SSRF 防护，仅放行公网 HTTP/HTTPS 地址。
 */
@Configuration
public class McpToolFilterConfig {

    private static final Set<String> ALLOWED_TOOLS = Set.of(
            "search",
            "fetch_page",
            "research"
    );

    @Bean
    public McpToolFilter mcpToolFilter() {
        return (connectionInfo, tool) -> ALLOWED_TOOLS.contains(tool.name());
    }
}

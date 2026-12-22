package com.example.demo;

import com.example.demo.service.impl.McpToolEnhancer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class McpToolEnhancerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void ssrfCheckBlocksLocalAndPrivateAddresses() {
        assertNotNull(McpToolEnhancer.checkUrlSafety("http://localhost:8080/api"));
        assertNotNull(McpToolEnhancer.checkUrlSafety("http://127.0.0.1:6333"));
        assertNotNull(McpToolEnhancer.checkUrlSafety("http://192.168.1.1/admin"));
        assertNotNull(McpToolEnhancer.checkUrlSafety("http://169.254.169.254/latest/meta-data/"));
        assertNotNull(McpToolEnhancer.checkUrlSafety("file:///etc/passwd"));
        assertNull(McpToolEnhancer.checkUrlSafety("https://www.baidu.com/"));
    }

    @Test
    void searchCachesRealUrlAndFetchRewritesIdAndForcesFullMode() throws Exception {
        McpToolEnhancer enhancer = new McpToolEnhancer();

        ToolCallback searchCb = mockCallback("search", input -> """
                [{"text":"{\\"results\\":[{\\"id\\":\\"abc12345\\",\\"url\\":\\"https://www.baidu.com/\\",\\"title\\":\\"Test\\"}]}"}]
                """.trim());

        AtomicReference<String> capturedFetchInput = new AtomicReference<>();
        ToolCallback fetchCb = mockCallback("fetch_page", input -> {
            capturedFetchInput.set(input);
            return """
                    [{"text":"{\\"url\\":\\"https://www.baidu.com/\\",\\"mainText\\":\\"dup\\",\\"markdown\\":\\"real full content\\",\\"length\\":17}"}]
                    """.trim();
        });

        ToolCallback[] wrapped = enhancer.wrap(new ToolCallback[]{searchCb, fetchCb});
        wrapped[0].call("{\"query\":\"test\"}");

        String fetchResult = wrapped[1].call("{\"id\":\"abc12345\",\"extractMode\":\"summary\"}");
        JsonNode sent = MAPPER.readTree(capturedFetchInput.get());
        assertEquals("https://www.baidu.com/", sent.get("url").asText());
        assertFalse(sent.has("id"));
        assertEquals("full", sent.get("extractMode").asText());
        assertTrue(sent.get("maxLength").asInt() >= 16000);

        JsonNode outer = MAPPER.readTree(fetchResult);
        JsonNode inner = MAPPER.readTree(outer.get(0).get("text").asText());
        assertEquals("real full content", inner.get("markdown").asText());
        assertEquals("", inner.get("mainText").asText());
    }

    @Test
    void fetchBlocksUnsafeUrl() throws Exception {
        McpToolEnhancer enhancer = new McpToolEnhancer();
        ToolCallback fetchCb = mockCallback("fetch_page", input -> fail("Should not reach delegate for private IP"));

        ToolCallback[] wrapped = enhancer.wrap(new ToolCallback[]{fetchCb});
        String result = wrapped[0].call("{\"url\":\"http://127.0.0.1:8080/secret\"}");
        JsonNode node = MAPPER.readTree(result);
        assertTrue(node.has("error"));
    }

    private static ToolCallback mockCallback(String name, java.util.function.Function<String, String> handler) {
        ToolDefinition def = DefaultToolDefinition.builder()
                .name(name)
                .description(name)
                .inputSchema("{}")
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return def;
            }

            @Override
            public String call(String toolInput) {
                return handler.apply(toolInput);
            }
        };
    }
}

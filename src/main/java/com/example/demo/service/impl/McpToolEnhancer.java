package com.example.demo.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 增强 MCP 联网工具回调：
 * 1. 对 fetch_page / 重定向解析实施 SSRF 校验，阻止访问本地或内网地址；
 * 2. 解析 360/百度/搜狗搜索返回的加密跳转链接（如 so.com/link?m=...），还原真实目标 URL；
 * 3. 强制网页抓取使用 full 模式与足够的字符上限，避免 summary 模式丢失 div/table 中的实时数据。
 */
@Component
public class McpToolEnhancer {

    private static final Logger log = LoggerFactory.getLogger(McpToolEnhancer.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int DEFAULT_FETCH_MAX_LENGTH = 16000;
    private static final int RESEARCH_PAGE_MAX_LENGTH = 12000;
    private static final int MAX_CACHE_SIZE = 500;
    private static final int MAX_REDIRECT_HOPS = 3;
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final Pattern JS_REDIRECT_PATTERN = Pattern.compile(
            "(?:window\\.location(?:\\.replace|\\s*=)|location\\.replace|location\\.href\\s*=)\\s*\\(?\\s*[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern META_REFRESH_PATTERN = Pattern.compile(
            "<meta[^>]+http-equiv\\s*=\\s*[\"']?refresh[\"']?[^>]+content\\s*=\\s*[\"'][^\"']*?url\\s*=\\s*([^\"'>\\s]+)",
            Pattern.CASE_INSENSITIVE);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private final Map<String, String> idToRealUrl = boundedCache();
    private final Map<String, String> wrapperToRealUrl = boundedCache();

    private static Map<String, String> boundedCache() {
        return Collections.synchronizedMap(new LinkedHashMap<>(128, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                return size() > MAX_CACHE_SIZE;
            }
        });
    }

    /**
     * 包装 MCP 工具回调列表。
     */
    public ToolCallback[] wrap(ToolCallback[] rawCallbacks) {
        if (rawCallbacks == null || rawCallbacks.length == 0) {
            return new ToolCallback[0];
        }
        ToolCallback fetchDelegate = findDelegate(rawCallbacks, "fetch_page");
        ToolCallback[] wrapped = new ToolCallback[rawCallbacks.length];
        for (int i = 0; i < rawCallbacks.length; i++) {
            ToolCallback cb = rawCallbacks[i];
            if (cb != null) {
                wrapped[i] = new EnhancedToolCallback(cb, fetchDelegate);
            }
        }
        return wrapped;
    }

    private ToolCallback findDelegate(ToolCallback[] callbacks, String name) {
        for (ToolCallback cb : callbacks) {
            if (cb != null && name.equals(cb.getToolDefinition().name())) {
                return cb;
            }
        }
        return null;
    }

    private final class EnhancedToolCallback implements ToolCallback {

        private final ToolCallback delegate;
        private final ToolCallback fetchDelegate;
        private final String toolName;

        private EnhancedToolCallback(ToolCallback delegate, ToolCallback fetchDelegate) {
            this.delegate = delegate;
            this.fetchDelegate = fetchDelegate;
            this.toolName = delegate.getToolDefinition().name();
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return delegate.getToolDefinition();
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            String effectiveInput = toolInput;

            if ("fetch_page".equals(toolName)) {
                PreparedFetch prepared = prepareFetchInput(toolInput);
                if (prepared.blockError != null) {
                    log.warn("已拦截不安全的 fetch_page 请求：{}，input={}", prepared.blockError, toolInput);
                    return "{\"error\":\"" + prepared.blockError + "\"}";
                }
                effectiveInput = prepared.rewrittenInput;
            } else if ("research".equals(toolName)) {
                effectiveInput = prepareResearchInput(toolInput);
            }

            log.info("MCP 工具调用开始：tool={}, input={}", toolName, effectiveInput);
            String rawResult = delegate.call(effectiveInput);
            String enhancedResult = enhanceResult(toolName, effectiveInput, rawResult, fetchDelegate);

            int len = enhancedResult == null ? 0 : enhancedResult.length();
            String preview = enhancedResult == null ? "null" : enhancedResult.replaceAll("\\s+", " ");
            if (preview.length() > 300) {
                preview = preview.substring(0, 300) + "...";
            }
            log.info("MCP 工具调用完成：tool={}, resultLength={}, preview={}", toolName, len, preview);
            return enhancedResult;
        }
    }

    private static final class PreparedFetch {
        final String rewrittenInput;
        final String blockError;

        PreparedFetch(String rewrittenInput, String blockError) {
            this.rewrittenInput = rewrittenInput;
            this.blockError = blockError;
        }
    }

    private PreparedFetch prepareFetchInput(String toolInput) {
        if (toolInput == null || toolInput.isBlank()) {
            return new PreparedFetch(toolInput, null);
        }
        try {
            JsonNode parsed = MAPPER.readTree(toolInput);
            if (!(parsed instanceof ObjectNode obj)) {
                return new PreparedFetch(toolInput, null);
            }

            String resolvedUrl = null;
            JsonNode idNode = obj.get("id");
            JsonNode urlNode = obj.get("url");

            if (urlNode != null && !urlNode.isNull() && !urlNode.asText().isBlank()) {
                resolvedUrl = resolveIfWrapper(urlNode.asText().trim());
            } else if (idNode != null && !idNode.isNull() && !idNode.asText().isBlank()) {
                resolvedUrl = idToRealUrl.get(idNode.asText().trim());
            }

            if (resolvedUrl != null) {
                String blockReason = checkUrlSafety(resolvedUrl);
                if (blockReason != null) {
                    return new PreparedFetch(null, blockReason);
                }
                obj.put("url", resolvedUrl);
                obj.remove("id");
            }

            // full 模式会保留 div/table 中的实时数据（summary 会把非 <p>/<li> 内容过滤掉）
            obj.put("extractMode", "full");
            JsonNode maxLenNode = obj.get("maxLength");
            if (maxLenNode == null || !maxLenNode.isInt() || maxLenNode.asInt() < DEFAULT_FETCH_MAX_LENGTH) {
                obj.put("maxLength", DEFAULT_FETCH_MAX_LENGTH);
            }
            return new PreparedFetch(MAPPER.writeValueAsString(obj), null);
        } catch (Exception e) {
            return new PreparedFetch(null, "参数解析失败：" + e.getMessage());
        }
    }

    private String prepareResearchInput(String toolInput) {
        if (toolInput == null || toolInput.isBlank()) {
            return toolInput;
        }
        try {
            JsonNode parsed = MAPPER.readTree(toolInput);
            if (!(parsed instanceof ObjectNode obj)) {
                return toolInput;
            }
            obj.put("extractMode", "full");
            JsonNode maxLenNode = obj.get("maxPageLength");
            if (maxLenNode == null || !maxLenNode.isInt() || maxLenNode.asInt() < RESEARCH_PAGE_MAX_LENGTH) {
                obj.put("maxPageLength", RESEARCH_PAGE_MAX_LENGTH);
            }
            return MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            return toolInput;
        }
    }

    private String enhanceResult(String toolName, String effectiveInput, String rawResult, ToolCallback fetchDelegate) {
        if (rawResult == null || rawResult.isBlank()) {
            return rawResult;
        }
        try {
            JsonNode outer = MAPPER.readTree(rawResult);
            ArrayNode wrapperArray = null;
            ObjectNode payload = null;

            if (outer instanceof ArrayNode arr && !arr.isEmpty() && arr.get(0).has("text")) {
                wrapperArray = arr;
                JsonNode inner = MAPPER.readTree(arr.get(0).get("text").asText());
                if (inner instanceof ObjectNode obj) {
                    payload = obj;
                }
            } else if (outer instanceof ObjectNode obj) {
                payload = obj;
            }

            if (payload == null) {
                return rawResult;
            }

            boolean modified = false;
            if ("search".equals(toolName)) {
                modified = enhanceSearchPayload(payload);
            } else if ("fetch_page".equals(toolName)) {
                modified = enhanceFetchPayload(payload, effectiveInput, fetchDelegate);
            } else if ("research".equals(toolName)) {
                modified = enhanceResearchPayload(payload, fetchDelegate);
            }

            if (!modified) {
                return rawResult;
            }

            String updatedPayload = MAPPER.writeValueAsString(payload);
            if (wrapperArray != null) {
                ((ObjectNode) wrapperArray.get(0)).put("text", updatedPayload);
                return MAPPER.writeValueAsString(wrapperArray);
            }
            return updatedPayload;
        } catch (Exception e) {
            log.debug("解析或增强 MCP 工具返回失败：tool={}, err={}", toolName, e.getMessage());
            return rawResult;
        }
    }

    private boolean enhanceSearchPayload(ObjectNode payload) {
        JsonNode resultsNode = payload.get("results");
        if (!(resultsNode instanceof ArrayNode results) || results.isEmpty()) {
            return false;
        }
        return resolveResultListUrls(results);
    }

    private boolean enhanceFetchPayload(ObjectNode payload, String effectiveInput, ToolCallback fetchDelegate) {
        boolean modified = false;
        int length = payload.path("length").asInt(0);
        String currentUrl = payload.path("url").asText("");

        // 若抓取结果为空（如遇到 HTML JS/meta 跳转页），尝试解析跳转并重抓一次
        if (length == 0 && !currentUrl.isBlank() && fetchDelegate != null) {
            String realUrl = resolveHtmlOrHttpRedirect(currentUrl);
            if (realUrl != null && !realUrl.equals(currentUrl) && checkUrlSafety(realUrl) == null) {
                try {
                    ObjectNode retryArgs = MAPPER.createObjectNode();
                    retryArgs.put("url", realUrl);
                    retryArgs.put("extractMode", "full");
                    retryArgs.put("maxLength", DEFAULT_FETCH_MAX_LENGTH);
                    log.info("检测到空页面跳转，自动重抓真实地址：{} -> {}", currentUrl, realUrl);
                    String retried = fetchDelegate.call(MAPPER.writeValueAsString(retryArgs));
                    ObjectNode retriedPayload = extractInnerObject(retried);
                    if (retriedPayload != null && retriedPayload.path("length").asInt(0) > 0) {
                        payload.removeAll();
                        payload.setAll(retriedPayload);
                        modified = true;
                    }
                } catch (Exception e) {
                    log.warn("空页面跳转重抓失败：url={}, err={}", realUrl, e.getMessage());
                }
            }
        }

        // full 模式下去掉重复的 mainText，节省模型上下文 token
        if (!payload.path("markdown").asText("").isBlank() && payload.has("mainText")) {
            payload.put("mainText", "");
            modified = true;
        }
        return modified;
    }

    private boolean enhanceResearchPayload(ObjectNode payload, ToolCallback fetchDelegate) {
        boolean modified = false;
        JsonNode overviewResults = payload.path("overview").path("results");
        if (overviewResults instanceof ArrayNode results && !results.isEmpty()) {
            modified |= resolveResultListUrls(results);
        }

        JsonNode pagesNode = payload.get("pages");
        if (!(pagesNode instanceof ArrayNode pages) || pages.isEmpty() || fetchDelegate == null) {
            return modified;
        }

        List<CompletableFuture<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            JsonNode pageNode = pages.get(i);
            if (!(pageNode instanceof ObjectNode pageObj)) {
                continue;
            }
            String id = pageObj.path("id").asText("");
            String pageUrl = pageObj.path("url").asText("");
            int len = pageObj.path("length").asInt(0);
            boolean needRefetch = len == 0 || isRedirectWrapper(pageUrl) || pageObj.has("error");
            if (!needRefetch) {
                continue;
            }

            String candidate = idToRealUrl.getOrDefault(id, pageUrl);
            tasks.add(CompletableFuture.runAsync(() -> {
                String realUrl = resolveIfWrapper(candidate);
                if (realUrl == null || realUrl.equals(pageUrl) && len > 0) {
                    return;
                }
                if (realUrl.equals(pageUrl)) {
                    realUrl = resolveHtmlOrHttpRedirect(pageUrl);
                }
                if (realUrl == null || checkUrlSafety(realUrl) != null) {
                    return;
                }
                try {
                    ObjectNode fetchArgs = MAPPER.createObjectNode();
                    fetchArgs.put("url", realUrl);
                    fetchArgs.put("extractMode", "full");
                    fetchArgs.put("maxLength", RESEARCH_PAGE_MAX_LENGTH);
                    ObjectNode fetched = extractInnerObject(fetchDelegate.call(MAPPER.writeValueAsString(fetchArgs)));
                    if (fetched != null && fetched.path("length").asInt(0) > 0) {
                        synchronized (pageObj) {
                            pageObj.put("url", realUrl);
                            pageObj.put("title", fetched.path("title").asText(pageObj.path("title").asText("")));
                            pageObj.put("content", fetched.path("markdown").asText(""));
                            pageObj.put("length", fetched.path("length").asInt(0));
                            pageObj.put("truncated", fetched.path("truncated").asBoolean(false));
                            pageObj.remove("error");
                        }
                    }
                } catch (Exception e) {
                    log.warn("research 补抓页面失败：url={}, err={}", realUrl, e.getMessage());
                }
            }));
        }

        if (!tasks.isEmpty()) {
            try {
                CompletableFuture.allOf(tasks.toArray(new CompletableFuture[0])).get(8, TimeUnit.SECONDS);
                modified = true;
            } catch (Exception e) {
                log.warn("research 补抓页面等待超时：{}", e.getMessage());
            }
        }
        return modified;
    }

    private boolean resolveResultListUrls(ArrayNode results) {
        List<CompletableFuture<Boolean>> futures = new ArrayList<>();
        for (JsonNode node : results) {
            if (!(node instanceof ObjectNode item)) {
                continue;
            }
            String id = item.path("id").asText("");
            String rawUrl = item.path("url").asText("");
            if (rawUrl.isBlank()) {
                continue;
            }
            if (!isRedirectWrapper(rawUrl)) {
                if (!id.isBlank()) {
                    idToRealUrl.put(id, rawUrl);
                }
                continue;
            }

            futures.add(CompletableFuture.supplyAsync(() -> {
                String realUrl = resolveIfWrapper(rawUrl);
                if (realUrl != null && !realUrl.equals(rawUrl)) {
                    synchronized (item) {
                        item.put("url", realUrl);
                        try {
                            String host = URI.create(realUrl).getHost();
                            if (host != null && !host.isBlank()) {
                                item.put("domain", host.toLowerCase(Locale.ROOT));
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    if (!id.isBlank()) {
                        idToRealUrl.put(id, realUrl);
                    }
                    return true;
                }
                return false;
            }));
        }

        if (futures.isEmpty()) {
            return false;
        }

        boolean anyChanged = false;
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("批量解析搜索跳转链接超时：{}", e.getMessage());
        }
        for (CompletableFuture<Boolean> f : futures) {
            if (f.isDone() && !f.isCompletedExceptionally()) {
                anyChanged |= Boolean.TRUE.equals(f.join());
            }
        }
        return anyChanged;
    }

    private ObjectNode extractInnerObject(String rawResult) {
        if (rawResult == null || rawResult.isBlank()) {
            return null;
        }
        try {
            JsonNode outer = MAPPER.readTree(rawResult);
            if (outer instanceof ArrayNode arr && !arr.isEmpty() && arr.get(0).has("text")) {
                JsonNode inner = MAPPER.readTree(arr.get(0).get("text").asText());
                return inner instanceof ObjectNode obj ? obj : null;
            }
            return outer instanceof ObjectNode obj ? obj : null;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isRedirectWrapper(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String host = uri.getHost();
            String path = uri.getPath();
            if (host == null || path == null) {
                return false;
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            return ((lowerHost.endsWith("so.com") || lowerHost.endsWith("baidu.com") || lowerHost.endsWith("sogou.com"))
                    && path.startsWith("/link"));
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveIfWrapper(String url) {
        if (!isRedirectWrapper(url)) {
            return url;
        }
        String cached = wrapperToRealUrl.get(url);
        if (cached != null) {
            return cached;
        }
        String resolved = resolveHtmlOrHttpRedirect(url);
        if (resolved != null && !resolved.equals(url)) {
            wrapperToRealUrl.put(url, resolved);
            return resolved;
        }
        return url;
    }

    private String resolveHtmlOrHttpRedirect(String startUrl) {
        String current = startUrl;
        for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {
            if (checkUrlSafety(current) != null) {
                return null;
            }
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(current))
                        .timeout(Duration.ofSeconds(3))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "text/html,application/xhtml+xml")
                        .GET()
                        .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();

                if (status >= 300 && status < 400) {
                    String location = response.headers().firstValue("Location").orElse(null);
                    if (location == null || location.isBlank()) {
                        break;
                    }
                    current = URI.create(current).resolve(location.trim()).toString();
                    continue;
                }

                if (status >= 200 && status < 300) {
                    String body = response.body();
                    if (body == null || body.isBlank() || body.length() > 16384) {
                        break;
                    }
                    String next = extractHtmlRedirectTarget(body);
                    if (next == null || next.isBlank()) {
                        break;
                    }
                    String resolvedNext = URI.create(current).resolve(next.trim()).toString();
                    if (resolvedNext.equals(current)) {
                        break;
                    }
                    current = resolvedNext;
                    continue;
                }
                break;
            } catch (Exception e) {
                log.debug("解析跳转链接失败：url={}, err={}", current, e.getMessage());
                break;
            }
        }
        return checkUrlSafety(current) == null ? current : null;
    }

    private String extractHtmlRedirectTarget(String html) {
        Matcher jsMatcher = JS_REDIRECT_PATTERN.matcher(html);
        if (jsMatcher.find()) {
            return jsMatcher.group(1);
        }
        Matcher metaMatcher = META_REFRESH_PATTERN.matcher(html);
        if (metaMatcher.find()) {
            return metaMatcher.group(1);
        }
        return null;
    }

    /**
     * 校验 URL 是否为安全的公网 http(s) 地址，防止 SSRF 访问本机/内网/云元数据服务。
     * 返回 null 表示安全，否则返回拦截原因。
     */
    public static String checkUrlSafety(String url) {
        if (url == null || url.isBlank()) {
            return "目标 URL 不能为空";
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return "仅允许抓取 http/https 协议的公开网页";
            }
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return "目标 URL 缺少有效主机名";
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            if ("localhost".equals(lowerHost) || lowerHost.endsWith(".local")) {
                return "禁止访问本地或内网地址";
            }
            for (InetAddress addr : InetAddress.getAllByName(host)) {
                if (addr.isAnyLocalAddress()
                        || addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress()
                        || addr.isMulticastAddress()) {
                    return "禁止访问内网或保留 IP 地址";
                }
            }
            return null;
        } catch (Exception e) {
            return "目标 URL 校验失败：" + e.getMessage();
        }
    }
}

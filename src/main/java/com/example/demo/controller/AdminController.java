package com.example.demo.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.demo.common.Result;
import com.example.demo.common.ResultCode;
import com.example.demo.dto.request.AdminSessionSaveRequest;
import com.example.demo.dto.request.AdminUserSaveRequest;
import com.example.demo.entity.ChatMessage;
import com.example.demo.entity.ChatSession;
import com.example.demo.entity.User;
import com.example.demo.mapper.ChatMessageMapper;
import com.example.demo.mapper.ChatSessionMapper;
import com.example.demo.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 管理端接口：仅 admin 角色可访问。
 * 所有接口先校验 request 中的 role（由 JwtInterceptor 写入）。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final UserMapper userMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AdminController(UserMapper userMapper,
                           ChatSessionMapper chatSessionMapper,
                           ChatMessageMapper chatMessageMapper) {
        this.userMapper = userMapper;
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
    }

    /** 校验管理员权限，返回 null 表示通过，否则返回错误 Result */
    private Result<Object> checkAdmin(HttpServletRequest request) {
        Object role = request.getAttribute("role");
        if (!"admin".equals(role)) {
            return Result.error(ResultCode.FORBIDDEN);
        }
        return null;
    }

    /** 管理端概览统计 */
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview(HttpServletRequest request) {
        Result<Object> forbidden = checkAdmin(request);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userCount", userMapper.selectCount(null));
        data.put("sessionCount", chatSessionMapper.selectCount(null));
        data.put("messageCount", chatMessageMapper.selectCount(null));
        return Result.success("获取成功", data);
    }

    /** 用户列表（不返回密码） */
    @GetMapping("/users")
    public Result<List<Map<String, Object>>> users(HttpServletRequest request) {
        Result<Object> forbidden = checkAdmin(request);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        List<User> users = userMapper.selectList(
                new LambdaQueryWrapper<User>().orderByAsc(User::getId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (User u : users) {
            result.add(userToMap(u));
        }
        return Result.success("获取成功", result);
    }

    /** 新增用户 */
    @PostMapping("/users")
    public Result<Void> createUser(@RequestBody AdminUserSaveRequest request, HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        String password = request.getPassword() == null ? "" : request.getPassword();
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "请输入正确的邮箱地址");
        }
        if (password.length() < 6 || password.length() > 32) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "密码长度需为 6~32 位");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, email)) > 0) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "邮箱已存在");
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setUsername(request.getUsername());
        user.setRole(normalizeRole(request.getRole()));
        user.setCreatedAt(LocalDateTime.now());
        userMapper.insert(user);
        return Result.success("新增成功", null);
    }

    /** 编辑用户 */
    @PutMapping("/users/{id}")
    public Result<Void> updateUser(@PathVariable Long id,
                                   @RequestBody AdminUserSaveRequest request,
                                   HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        User user = userMapper.selectById(id);
        if (user == null) {
            return Result.error(ResultCode.NOT_FOUND.getCode(), "用户不存在");
        }

        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "请输入正确的邮箱地址");
        }
        Long sameEmail = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getEmail, email).ne(User::getId, id));
        if (sameEmail > 0) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "邮箱已存在");
        }

        // 不允许把最后一个管理员降级为普通用户
        String newRole = normalizeRole(request.getRole());
        if ("user".equals(newRole) && "admin".equals(user.getRole()) && countAdmins() <= 1) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "不能降级最后一个管理员");
        }

        user.setEmail(email);
        user.setUsername(request.getUsername());
        user.setRole(newRole);
        String password = request.getPassword();
        if (password != null && !password.isBlank()) {
            if (password.length() < 6 || password.length() > 32) {
                return Result.error(ResultCode.PARAM_ERROR.getCode(), "密码长度需为 6~32 位");
            }
            user.setPassword(passwordEncoder.encode(password));
        }
        userMapper.updateById(user);
        return Result.success("更新成功", null);
    }

    /** 删除用户（级联删除其会话与消息，禁止删除自己和最后一个管理员） */
    @DeleteMapping("/users/{id}")
    public Result<Void> deleteUser(@PathVariable Long id, HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        Object currentUserId = httpRequest.getAttribute("userId");
        if (currentUserId != null && id.equals(((Number) currentUserId).longValue())) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "不能删除当前登录的管理员账号");
        }

        User user = userMapper.selectById(id);
        if (user == null) {
            return Result.error(ResultCode.NOT_FOUND.getCode(), "用户不存在");
        }
        if ("admin".equals(user.getRole()) && countAdmins() <= 1) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "不能删除最后一个管理员");
        }

        // 级联删除：先删消息，再删会话，最后删用户
        List<Long> sessionIds = chatSessionMapper.selectList(
                        new LambdaQueryWrapper<ChatSession>().select(ChatSession::getId)
                                .eq(ChatSession::getUserId, id))
                .stream().map(ChatSession::getId).toList();
        for (Long sessionId : sessionIds) {
            chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                    .eq(ChatMessage::getSessionId, sessionId));
        }
        chatSessionMapper.delete(new LambdaQueryWrapper<ChatSession>().eq(ChatSession::getUserId, id));
        userMapper.deleteById(id);
        return Result.success("删除成功", null);
    }

    /** 会话列表（含所属用户邮箱） */
    @GetMapping("/sessions")
    public Result<List<Map<String, Object>>> sessions(HttpServletRequest request) {
        Result<Object> forbidden = checkAdmin(request);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        List<ChatSession> sessions = chatSessionMapper.selectList(
                new LambdaQueryWrapper<ChatSession>().orderByDesc(ChatSession::getUpdatedAt));
        List<Map<String, Object>> result = new ArrayList<>();
        for (ChatSession s : sessions) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", s.getId());
            item.put("userId", s.getUserId());
            item.put("title", s.getTitle());
            item.put("createdAt", s.getCreatedAt());
            item.put("updatedAt", s.getUpdatedAt());
            User owner = userMapper.selectById(s.getUserId());
            item.put("email", owner == null ? "" : owner.getEmail());
            item.put("messageCount", chatMessageMapper.selectCount(
                    new LambdaQueryWrapper<ChatMessage>().eq(ChatMessage::getSessionId, s.getId())));
            result.add(item);
        }
        return Result.success("获取成功", result);
    }

    /** 新增会话 */
    @PostMapping("/sessions")
    public Result<Void> createSession(@RequestBody AdminSessionSaveRequest request, HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        if (request.getUserId() == null || userMapper.selectById(request.getUserId()) == null) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "所属用户不存在");
        }
        String title = request.getTitle() == null || request.getTitle().isBlank()
                ? "新对话" : request.getTitle().trim();

        ChatSession session = new ChatSession();
        session.setUserId(request.getUserId());
        session.setTitle(title);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.insert(session);
        return Result.success("新增成功", null);
    }

    /** 编辑会话 */
    @PutMapping("/sessions/{id}")
    public Result<Void> updateSession(@PathVariable Long id,
                                      @RequestBody AdminSessionSaveRequest request,
                                      HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        ChatSession session = chatSessionMapper.selectById(id);
        if (session == null) {
            return Result.error(ResultCode.NOT_FOUND.getCode(), "会话不存在");
        }
        if (request.getUserId() != null) {
            if (userMapper.selectById(request.getUserId()) == null) {
                return Result.error(ResultCode.PARAM_ERROR.getCode(), "所属用户不存在");
            }
            session.setUserId(request.getUserId());
        }
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            session.setTitle(request.getTitle().trim());
        }
        session.setUpdatedAt(LocalDateTime.now());
        chatSessionMapper.updateById(session);
        return Result.success("更新成功", null);
    }

    /** 删除会话（级联删除其消息） */
    @DeleteMapping("/sessions/{id}")
    public Result<Void> deleteSession(@PathVariable Long id, HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        if (chatSessionMapper.selectById(id) == null) {
            return Result.error(ResultCode.NOT_FOUND.getCode(), "会话不存在");
        }
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>().eq(ChatMessage::getSessionId, id));
        chatSessionMapper.deleteById(id);
        return Result.success("删除成功", null);
    }

    // ==================== 功能一：用户封禁/解封 ====================

    /** 封禁/解封用户 */
    @PutMapping("/users/{id}/status")
    public Result<Void> updateUserStatus(@PathVariable Long id,
                                         @RequestBody Map<String, String> body,
                                         HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        String status = body.get("status");
        if (!"active".equals(status) && !"banned".equals(status)) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "状态只能是 active 或 banned");
        }

        User user = userMapper.selectById(id);
        if (user == null) {
            return Result.error(ResultCode.NOT_FOUND.getCode(), "用户不存在");
        }
        Object currentUserId = httpRequest.getAttribute("userId");
        if (currentUserId != null && id.equals(((Number) currentUserId).longValue())) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "不能封禁当前登录的管理员账号");
        }
        if ("banned".equals(status) && "admin".equals(user.getRole())) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "不能封禁管理员账号");
        }

        user.setStatus(status);
        userMapper.updateById(user);
        return Result.success("状态更新成功", null);
    }

    // ==================== 功能二：消息内容审核 ====================

    /** 消息分页查询（可按关键词、角色筛选） */
    @GetMapping("/messages")
    public Result<Map<String, Object>> messages(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        page = Math.max(1, page);
        size = Math.min(100, Math.max(1, size));

        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(ChatMessage::getContent, keyword.trim());
        }
        if (role != null && !role.isBlank()
                && ("user".equals(role) || "assistant".equals(role))) {
            wrapper.eq(ChatMessage::getRole, role);
        }
        wrapper.orderByDesc(ChatMessage::getId);

        long total = chatMessageMapper.selectCount(wrapper);
        int offset = (page - 1) * size;
        wrapper.last("LIMIT " + offset + "," + size);
        List<ChatMessage> messages = chatMessageMapper.selectList(wrapper);

        List<Map<String, Object>> items = new ArrayList<>();
        for (ChatMessage m : messages) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.getId());
            item.put("sessionId", m.getSessionId());
            item.put("role", m.getRole());
            item.put("content", m.getContent());
            item.put("createdAt", m.getCreatedAt());
            ChatSession session = chatSessionMapper.selectById(m.getSessionId());
            if (session != null) {
                item.put("sessionTitle", session.getTitle());
                User owner = userMapper.selectById(session.getUserId());
                item.put("email", owner == null ? "" : owner.getEmail());
            } else {
                item.put("sessionTitle", "");
                item.put("email", "");
            }
            items.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("page", page);
        data.put("size", size);
        data.put("list", items);
        return Result.success("获取成功", data);
    }

    /** 删除单条消息（内容审核） */
    @DeleteMapping("/messages/{id}")
    public Result<Void> deleteMessage(@PathVariable Long id, HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }
        chatMessageMapper.deleteById(id);
        return Result.success("删除成功", null);
    }

    // ==================== 功能三：运营数据统计 ====================

    /** 运营统计：近7天消息趋势 + 角色分布 + 活跃用户 Top5 */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats(HttpServletRequest httpRequest) {
        Result<Object> forbidden = checkAdmin(httpRequest);
        if (forbidden != null) {
            return Result.error(forbidden.getCode(), forbidden.getMsg());
        }

        Map<String, Object> data = new LinkedHashMap<>();

        // 角色分布
        Map<String, Object> roleDist = new LinkedHashMap<>();
        roleDist.put("user", chatMessageMapper.selectCount(
                new LambdaQueryWrapper<ChatMessage>().eq(ChatMessage::getRole, "user")));
        roleDist.put("assistant", chatMessageMapper.selectCount(
                new LambdaQueryWrapper<ChatMessage>().eq(ChatMessage::getRole, "assistant")));
        data.put("roleDistribution", roleDist);

        // 活跃用户 Top5（按会话数统计）
        List<Map<String, Object>> activeUsers = new ArrayList<>();
        List<User> users = userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getRole, "user"));
        for (User u : users) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", u.getId());
            item.put("email", u.getEmail());
            item.put("username", u.getUsername());
            item.put("sessionCount", chatSessionMapper.selectCount(
                    new LambdaQueryWrapper<ChatSession>().eq(ChatSession::getUserId, u.getId())));
            activeUsers.add(item);
        }
        activeUsers.sort((a, b) -> Long.compare(
                ((Number) b.get("sessionCount")).longValue(),
                ((Number) a.get("sessionCount")).longValue()));
        if (activeUsers.size() > 5) {
            activeUsers = new ArrayList<>(activeUsers.subList(0, 5));
        }
        data.put("activeUsers", activeUsers);

        // 近7天消息趋势
        List<Map<String, Object>> trend = new ArrayList<>();
        java.time.LocalDate today = java.time.LocalDate.now();
        for (int i = 6; i >= 0; i--) {
            java.time.LocalDate day = today.minusDays(i);
            java.time.LocalDateTime start = day.atStartOfDay();
            java.time.LocalDateTime end = day.plusDays(1).atStartOfDay();
            Long count = chatMessageMapper.selectCount(
                    new LambdaQueryWrapper<ChatMessage>()
                            .ge(ChatMessage::getCreatedAt, start)
                            .lt(ChatMessage::getCreatedAt, end));
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", day.toString());
            point.put("count", count);
            trend.add(point);
        }
        data.put("trend", trend);

        return Result.success("获取成功", data);
    }

    /** 统计管理员数量 */
    private long countAdmins() {
        return userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getRole, "admin"));
    }

    /** 规范化角色，非法值一律按 user 处理 */
    private String normalizeRole(String role) {
        return "admin".equalsIgnoreCase(role) ? "admin" : "user";
    }

    /** 用户转 Map（不返回密码） */
    private Map<String, Object> userToMap(User u) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", u.getId());
        item.put("email", u.getEmail());
        item.put("username", u.getUsername());
        item.put("role", u.getRole());
        item.put("createdAt", u.getCreatedAt());
        item.put("sessionCount", chatSessionMapper.selectCount(
                new LambdaQueryWrapper<ChatSession>().eq(ChatSession::getUserId, u.getId())));
        return item;
    }
}

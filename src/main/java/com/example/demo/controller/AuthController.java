
package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.common.ResultCode;
import com.example.demo.dto.request.LoginRequest;
import com.example.demo.dto.request.RegisterRequest;
import com.example.demo.dto.response.LoginResponse;
import com.example.demo.entity.User;
import com.example.demo.service.UserService;

import com.example.demo.utils.JwtUtil;
import org.springframework.web.bind.annotation.*;

import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** 邮箱格式校验 */
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /** 注册密码长度限制 */
    private static final int PASSWORD_MIN_LENGTH = 6;
    private static final int PASSWORD_MAX_LENGTH = 32;

    private final UserService userService;
    private final JwtUtil jwtUtil;

    // 构造方法注入 UserService
    public AuthController(UserService userService, JwtUtil jwtUtil) {
        this.userService = userService;
        this.jwtUtil = jwtUtil;
    }

    @PostMapping("/register")
    public Result<Void> register(@RequestBody RegisterRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        String password = request.getPassword() == null ? "" : request.getPassword();

        // 参数校验放在最前面，避免脏数据写进库
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "请输入正确的邮箱地址");
        }

        if (password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(),
                    "密码长度需为 " + PASSWORD_MIN_LENGTH + "~" + PASSWORD_MAX_LENGTH + " 位");
        }

        request.setEmail(email);

        // 将 DTO 交给 Service 处理注册业务
        boolean result = userService.register(request);

        if (!result) {
            return Result.error(404, "邮箱已经注册");
        }

        return Result.success("注册成功", null);
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        String password = request.getPassword() == null ? "" : request.getPassword();

        if (email.isEmpty() || password.isEmpty()) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "请输入邮箱和密码");
        }

        request.setEmail(email);

        User result = userService.login(request);

        if (result == null) {
            return Result.error(404, "邮箱或者密码错误");
        }

        // 被封禁账号禁止登录
        if ("banned".equals(result.getStatus())) {
            return Result.error(ResultCode.FORBIDDEN.getCode(), "账号已被封禁，请联系管理员");
        }

        String role = result.getRole() == null ? "user" : result.getRole();
        String token = jwtUtil.generateToken(result.getId(), result.getEmail(), role);
        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setUserId(result.getId());
        response.setEmail(result.getEmail());
        response.setRole(role);
        return Result.success("登录成功", response);
    }

}
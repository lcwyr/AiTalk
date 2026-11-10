
package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.dto.request.LoginRequest;
import com.example.demo.dto.request.RegisterRequest;
import com.example.demo.dto.response.LoginResponse;
import com.example.demo.entity.User;
import com.example.demo.service.UserService;

import com.example.demo.utils.JwtUtil;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final JwtUtil jwtUtil;

    // 构造方法注入 UserService
    public AuthController(UserService userService, JwtUtil jwtUtil) {
        this.userService = userService;
        this.jwtUtil = jwtUtil;
    }

    @PostMapping("/register")
    public Result<Void> register(@RequestBody RegisterRequest request) {
        String email = request.getEmail();
        String password = request.getPassword();
//        System.out.println("邮箱：" + email);
//        System.out.println("密码：" + password);
        // 将 DTO 交给 Service 处理注册业务
        boolean result = userService.register(request);

        if (!result) {
            return Result.error(404,"邮箱已经注册");
        }

        return Result.success("注册成功", null);
    }
    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest request) {
        String email = request.getEmail();
        String password = request.getPassword();
//        System.out.println("邮箱：" + email);
//        System.out.println("密码：" + password);
        User result = userService.login(request);

        if (result==null) {
            return Result.error(404,"邮箱或者密码错误");
        }

        String token = jwtUtil.generateToken(result.getId(), result.getEmail());
        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setUserId(result.getId());
        response.setEmail(result.getEmail());
        return Result.success("登录成功", response);
    }

}
//package com.example.demo.controller;
//
//
//import com.example.demo.common.Result;
//
//import com.example.demo.dto.request.RegisterRequest;
//import org.springframework.web.bind.annotation.*;
//
//@RestController
//@RequestMapping("/api/auth")
//
//public class AuthController {
//
//    @PostMapping("/register")
//    public Result<Void> register(@RequestBody RegisterRequest request) {
//
//        // 获取前端传来的数据
//        String email = request.getEmail();
//        String password = request.getPassword();
//
//        System.out.println("邮箱：" + email);
//        System.out.println("密码：" + password);
//
//        return Result.success("注册成功", null);
//    }
//}
package com.example.demo.controller;

import com.example.demo.common.Result;
import com.example.demo.dto.request.RegisterRequest;
import com.example.demo.service.UserService;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    // 构造方法注入 UserService
    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public Result<Void> register(@RequestBody RegisterRequest request) {

        // 将 DTO 交给 Service 处理注册业务
        boolean result = userService.register(request);

        if (!result) {
            return Result.error(404,"邮箱已经注册");
        }

        return Result.success("注册成功", null);
    }
}
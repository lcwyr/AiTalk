
package com.example.demo.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginResponse {

    // 登录凭证
    private String token;

    // 用户 ID
    private Long userId;

    // 用户邮箱
    private String email;

    // 角色：user / admin
    private String role;
}

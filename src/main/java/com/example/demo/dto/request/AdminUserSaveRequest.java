package com.example.demo.dto.request;

import lombok.Data;

/** 管理端新增/编辑用户请求 */
@Data
public class AdminUserSaveRequest {
    /** 编辑时必填，新增时为空 */
    private Long id;
    /** 邮箱 */
    private String email;
    /** 密码：新增必填，编辑时留空表示不改密码 */
    private String password;
    /** 昵称 */
    private String username;
    /** 角色：user / admin */
    private String role;
}

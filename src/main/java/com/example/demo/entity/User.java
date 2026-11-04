package com.example.demo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@TableName("users")
public class User {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("email")//数据库字段名
    private String email;

    @TableField("password")
    private String password;

    @TableField("username")
    private String username;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
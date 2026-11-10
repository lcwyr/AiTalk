
package com.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chat_message")
public class ChatMessage {

    // 消息ID
    @TableId(type = IdType.AUTO)
    private Long id;

    // 所属会话ID
    private Long sessionId;

    // 消息角色：user 或 assistant
    private String role;

    // 消息内容
    private String content;

    // 创建时间
    private LocalDateTime createdAt;
}

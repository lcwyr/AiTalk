
package com.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "chat_message", autoResultMap = true)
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

    // 消息附带的图片地址（JSON 数组，仅用户消息可能有）
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> images;

    // 创建时间
    private LocalDateTime createdAt;
}

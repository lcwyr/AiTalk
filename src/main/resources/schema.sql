-- AiTalk 数据库初始化脚本
-- Spring Boot 每次启动都会执行本文件（application.yml: spring.sql.init.mode=always）
-- 全部使用 CREATE TABLE IF NOT EXISTS，对已有表无任何影响，可重复执行

-- 用户表
CREATE TABLE IF NOT EXISTS users (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    email      VARCHAR(255) NOT NULL UNIQUE COMMENT '登录邮箱',
    password   VARCHAR(255) NOT NULL COMMENT 'BCrypt 加密后的密码',
    username   VARCHAR(64)  NULL,
    role       VARCHAR(20)  NOT NULL DEFAULT 'user' COMMENT '角色：user / admin',
    status     VARCHAR(20)  NOT NULL DEFAULT 'active' COMMENT '账号状态：active / banned',
    created_at DATETIME     NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='用户';

-- 会话表
CREATE TABLE IF NOT EXISTS chat_session (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL COMMENT '所属用户',
    title      VARCHAR(255) NOT NULL DEFAULT '新对话' COMMENT '会话标题',
    created_at DATETIME     NULL,
    updated_at DATETIME     NULL,
    INDEX idx_chat_session_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='会话';

-- 消息表
CREATE TABLE IF NOT EXISTS chat_message (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id BIGINT      NOT NULL COMMENT '所属会话',
    role       VARCHAR(20) NOT NULL COMMENT '角色：user / assistant',
    content    TEXT        NULL COMMENT '消息内容',
    images     TEXT        NULL COMMENT '图片地址 JSON 数组，仅用户消息可能有',
    created_at DATETIME    NULL,
    INDEX idx_chat_message_session (session_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='消息';

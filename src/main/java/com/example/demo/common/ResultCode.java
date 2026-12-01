package com.example.demo.common;

public enum ResultCode {
    // 通用状态码
    SUCCESS(200, "操作成功"),
    PARAM_ERROR(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或Token已过期"),
    FORBIDDEN(403, "无访问权限"),
    NOT_FOUND(404, "资源不存在"),
    SERVER_ERROR(500, "服务器内部错误"),

    // 业务自定义状态码（建议按模块划分区间，如10001开始是用户模块）
    USER_NOT_EXIST(10001, "用户不存在"),
    PASSWORD_ERROR(10002, "密码错误"),
    SESSION_NOT_FOUND(10003, "会话不存在或无权访问"); // 对应你之前代码里的异常

    private final Integer code;
    private final String message;

    // 枚举构造器必须私有
    ResultCode(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    public Integer getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    // 根据 code 反查枚举（数据库或外部系统传code时使用）
    public static ResultCode getByCode(Integer code) {
        for (ResultCode rc : values()) {
            if (rc.getCode().equals(code)) {
                return rc;
            }
        }
        return SERVER_ERROR; // 兜底，避免返回null导致NPE
    }
}
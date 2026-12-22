package com.example.demo.dto.request;

import lombok.Data;

/** 管理端新增/编辑会话请求 */
@Data
public class AdminSessionSaveRequest {
    /** 编辑时必填，新增时为空 */
    private Long id;
    /** 所属用户 ID */
    private Long userId;
    /** 会话标题 */
    private String title;
}

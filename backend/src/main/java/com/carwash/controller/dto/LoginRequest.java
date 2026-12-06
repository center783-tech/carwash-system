package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "帳號不可為空")
    private String username;

    @NotBlank(message = "密碼不可為空")
    private String password;

    /** 會員登入的分店；沒帶視為總店（舊版前端）。後台登入不使用 */
    private Long branchId;
}

package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** LIFF 登入：前端 liff.getIDToken() 取得的 ID token */
@Data
public class LiffLoginRequest {

    @NotBlank(message = "缺少 LINE ID token")
    private String idToken;
}

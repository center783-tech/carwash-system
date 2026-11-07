package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** LINE / Google 授權頁導回前端時網址帶的 code / state，由前端轉交後端 */
@Data
public class OAuthLoginRequest {

    @NotBlank(message = "缺少授權碼，請重新登入")
    private String code;

    @NotBlank(message = "缺少 state，請重新登入")
    private String state;
}

package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** LINE 授權頁導回前端時網址帶的 code / state，由前端轉交後端 */
@Data
public class LineLoginRequest {

    @NotBlank(message = "缺少 LINE 授權碼")
    private String code;

    @NotBlank(message = "缺少 state")
    private String state;
}

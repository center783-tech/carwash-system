package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** LINE 帳號尚未綁定時，用既有會員帳密完成綁定 */
@Data
public class LineBindRequest {

    @NotBlank(message = "綁定連結已失效，請重新使用 LINE 登入")
    private String ticket;

    @NotBlank(message = "帳號不可為空")
    private String username;

    @NotBlank(message = "密碼不可為空")
    private String password;
}

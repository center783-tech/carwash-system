package com.carwash.controller.dto;

import com.carwash.constant.RegexConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/** 後台帳號修改自己的密碼；已啟用兩步驟驗證的帳號 code 必填（驗證碼或備用碼） */
@Data
public class ChangeAdminPasswordRequest {

    @NotBlank(message = "請輸入目前密碼")
    @ToString.Exclude
    private String currentPassword;

    @NotBlank(message = "請輸入新密碼")
    @Pattern(regexp = RegexConstants.PASSWORD_REGEX, message = RegexConstants.PASSWORD_MESSAGE)
    @ToString.Exclude
    private String newPassword;

    @Size(max = 32, message = "驗證碼格式錯誤")
    @ToString.Exclude
    private String code;
}

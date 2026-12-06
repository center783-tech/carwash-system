package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class EmployeeRequest {

    @NotBlank(message = "員工姓名不可為空")
    @Size(max = 50, message = "員工姓名最多 50 字")
    private String name;

    /** 選填；有填的話要是 09 開頭共 10 碼的手機號碼 */
    @Pattern(regexp = "^(09\\d{8})?$", message = "電話格式錯誤，請輸入 09 開頭共 10 碼的手機號碼")
    private String phone;

    /** 選填；空白視為沒有職稱 */
    @Size(max = 30, message = "職稱最多 30 字")
    private String title;

    /** 分店；總部 ADMIN 建立時必填，店長與店員固定是自己的分店（忽略此欄） */
    private Long branchId;
}

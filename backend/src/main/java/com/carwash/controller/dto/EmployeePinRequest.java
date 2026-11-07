package com.carwash.controller.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class EmployeePinRequest {

    /** 4～6 位數字；空白代表清除 PIN */
    @Pattern(regexp = "^(\\d{4,6})?$", message = "PIN 碼請輸入 4～6 位數字")
    private String pin;
}

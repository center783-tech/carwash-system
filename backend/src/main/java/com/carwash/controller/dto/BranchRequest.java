package com.carwash.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BranchRequest {

    /** 建立時必填；建立後不可改（修改時忽略） */
    @Pattern(regexp = "^[a-z0-9-]{2,30}$", message = "分店代碼只能用小寫英文、數字與連字號，2~30 字")
    private String code;

    @NotBlank(message = "分店名稱不可為空")
    @Size(max = 50, message = "分店名稱最多 50 字")
    private String name;

    @Size(max = 200, message = "地址最多 200 字")
    private String address;

    @Size(max = 20, message = "電話最多 20 字")
    private String phone;

    /** 1 = 營業中、0 = 停用；新增時不填視為營業中 */
    private Integer status;

    private Integer sortOrder;
}

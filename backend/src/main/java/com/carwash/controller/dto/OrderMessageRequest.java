package com.carwash.controller.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OrderMessageRequest {

    /** 空白代表刪除留言 */
    @Size(max = 500, message = "留言最多 500 字")
    private String message;
}

package com.carwash.controller.dto;

import com.carwash.constant.ShiftPeriod;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class SessionOverrideBatchRequest {

    @NotEmpty(message = "請至少選擇一天")
    private List<LocalDate> dates;

    @NotNull(message = "請選擇班別")
    private ShiftPeriod period;

    /** true = 營業（例如加開晚班）；false = 休息（例如上午班休息） */
    @NotNull(message = "請選擇營業或休息")
    private Boolean open;
}

package com.carwash.controller.dto;

import com.carwash.constant.WeatherCity;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class WeatherSettingRequest {

    @NotNull(message = "請選擇縣市")
    private WeatherCity city;

    /** 分店；總部 ADMIN 建立時必填，店長與店員固定是自己的分店（忽略此欄） */
    private Long branchId;
}

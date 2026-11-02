package com.carwash.controller.dto;

import com.carwash.constant.WeatherCity;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class WeatherSettingRequest {

    @NotNull(message = "請選擇縣市")
    private WeatherCity city;
}

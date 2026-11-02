package com.carwash.controller.dto;

import com.carwash.constant.WeatherCity;

import java.util.Arrays;
import java.util.List;

/** 首頁天氣目前顯示的縣市（含座標），以及後台可選的縣市清單 */
public record WeatherSettingResponse(
        String city,
        String name,
        double latitude,
        double longitude,
        List<CityOption> cities) {

    public record CityOption(String key, String name) {
    }

    public static WeatherSettingResponse of(WeatherCity city) {
        List<CityOption> options = Arrays.stream(WeatherCity.values())
                .map(c -> new CityOption(c.name(), c.label()))
                .toList();
        return new WeatherSettingResponse(city.name(), city.label(), city.latitude(), city.longitude(), options);
    }
}

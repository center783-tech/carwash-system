package com.carwash.controller;

import com.carwash.constant.WeatherCity;
import com.carwash.controller.dto.WeatherSettingRequest;
import com.carwash.controller.dto.WeatherSettingResponse;
import com.carwash.entity.AppSetting;
import com.carwash.repository.AppSettingRepository;
import com.carwash.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "系統設定", description = "首頁天氣顯示的縣市；後台管理總覽可調整")
@RestController
@RequiredArgsConstructor
public class WeatherSettingController {

    private static final String KEY = "weather.city";
    private static final WeatherCity DEFAULT_CITY = WeatherCity.TAIPEI;

    private final AppSettingRepository appSettingRepository;

    /** 首頁天氣用：目前縣市與座標（未登入也能讀，SecurityConfig 有開放） */
    @GetMapping("/api/settings/weather")
    public ApiResponse<WeatherSettingResponse> get() {
        return ApiResponse.success(WeatherSettingResponse.of(currentCity()));
    }

    // 以下僅限後台（SecurityConfig 的 /api/admin/** 規則）

    @PutMapping("/api/admin/settings/weather")
    public ApiResponse<WeatherSettingResponse> update(@Valid @RequestBody WeatherSettingRequest req) {
        appSettingRepository.save(AppSetting.builder().key(KEY).value(req.getCity().name()).build());
        return ApiResponse.success("天氣縣市已更新", WeatherSettingResponse.of(req.getCity()));
    }

    /** 沒設定、或設定值已不在清單內（例如日後改了縣市代碼）時，退回預設的台北市 */
    private WeatherCity currentCity() {
        return appSettingRepository.findById(KEY)
                .map(s -> {
                    try {
                        return WeatherCity.valueOf(s.getValue());
                    } catch (IllegalArgumentException e) {
                        return DEFAULT_CITY;
                    }
                })
                .orElse(DEFAULT_CITY);
    }
}

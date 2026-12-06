package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestParam;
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
    /** 每間分店各一筆：branch.{id}.weather.city；總店沿用舊的 weather.city，不用搬資料 */
    private static String keyOf(Long branchId) {
        return com.carwash.entity.Branch.DEFAULT_ID == branchId ? KEY : "branch." + branchId + "." + KEY;
    }

    private static final WeatherCity DEFAULT_CITY = WeatherCity.TAIPEI;

    private final AppSettingRepository appSettingRepository;

    /** 首頁天氣用：目前縣市與座標（未登入也能讀，SecurityConfig 有開放） */
    @GetMapping("/api/settings/weather")
    public ApiResponse<WeatherSettingResponse> get(@RequestParam(required = false) Long branchId,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(WeatherSettingResponse.of(currentCity(AccessGuard.publicBranch(principal, branchId))));
    }

    // 以下僅限後台（SecurityConfig 的 /api/admin/** 規則）

    @PutMapping("/api/admin/settings/weather")
    public ApiResponse<WeatherSettingResponse> update(@Valid @RequestBody WeatherSettingRequest req,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        Long branchId = AccessGuard.writeBranch(principal, req.getBranchId());
        appSettingRepository.save(AppSetting.builder().key(keyOf(branchId)).value(req.getCity().name()).build());
        return ApiResponse.success("天氣縣市已更新", WeatherSettingResponse.of(req.getCity()));
    }

    /** 沒設定、或設定值已不在清單內（例如日後改了縣市代碼）時，退回預設的台北市 */
    private WeatherCity currentCity(Long branchId) {
        return appSettingRepository.findById(keyOf(branchId))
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

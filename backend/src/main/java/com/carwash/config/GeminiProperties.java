package com.carwash.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Google Gemini API 設定，對應 application.yml 的 gemini.*（API Key 請放 .env） */
@Data
@Component
@ConfigurationProperties(prefix = "gemini")
public class GeminiProperties {

    /** 至 https://aistudio.google.com/apikey 申請 */
    private String apiKey;

    /** 模型名稱，例如 gemini-2.5-flash */
    private String model = "gemini-2.5-flash";

    /** 回覆長度上限（token）；2.5 以後的模型「思考」也會吃這個額度，設太小可能沒有回覆 */
    private Integer maxOutputTokens = 2048;
}

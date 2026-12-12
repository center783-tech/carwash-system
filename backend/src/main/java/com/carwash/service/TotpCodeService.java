package com.carwash.service;

import com.carwash.config.TotpProperties;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorConfig;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.OptionalLong;

/**
 * 標準 TOTP（RFC 6238：SHA1、6 位、30 秒）。只負責產生密鑰、算驗證碼與 QR code，不碰資料庫。
 * 驗證時允許前後各 1 個時間步的誤差，並回傳命中的時間步，讓呼叫端做防重放。
 */
@Service
public class TotpCodeService {

    public static final long STEP_SECONDS = 30;
    /** 允許的時間步誤差（前後各 1 步） */
    public static final int ALLOWED_DRIFT_STEPS = 1;

    private final GoogleAuthenticator authenticator = new GoogleAuthenticator(
            new GoogleAuthenticatorConfig.GoogleAuthenticatorConfigBuilder()
                    .setTimeStepSizeInMillis(STEP_SECONDS * 1000)
                    .setCodeDigits(6)
                    .build());
    private final TotpProperties properties;
    private final Clock clock;

    public TotpCodeService(TotpProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** 新的 Base32 密鑰 */
    public String generateSecret() {
        return authenticator.createCredentials().getKey();
    }

    public long currentStep() {
        return clock.instant().getEpochSecond() / STEP_SECONDS;
    }

    /** 指定時間步的驗證碼（驗證與測試用，不對外回傳） */
    public int codeForStep(String secret, long step) {
        return authenticator.getTotpPassword(secret, step * STEP_SECONDS * 1000);
    }

    /** 驗證碼落在誤差範圍內就回傳命中的時間步，否則回傳 empty */
    public OptionalLong matchStep(String secret, String code) {
        if (code == null || !code.matches("\\d{6}")) {
            return OptionalLong.empty();
        }
        int input = Integer.parseInt(code);
        long current = currentStep();
        OptionalLong matched = OptionalLong.empty();
        // 三個時間步都算完再決定，不因為提早離開而洩漏是哪一步命中
        for (long step = current - ALLOWED_DRIFT_STEPS; step <= current + ALLOWED_DRIFT_STEPS; step++) {
            if (codeForStep(secret, step) == input) {
                matched = OptionalLong.of(step);
            }
        }
        return matched;
    }

    public String otpAuthUri(String accountName, String secret) {
        String issuer = enc(properties.getIssuer());
        return "otpauth://totp/" + issuer + ":" + enc(accountName)
                + "?secret=" + secret + "&issuer=" + issuer + "&algorithm=SHA1&digits=6&period=" + STEP_SECONDS;
    }

    /** QR code 的 PNG，Base64 編碼（前端用 data:image/png;base64, 前綴顯示） */
    public String qrPngBase64(String content) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 256, 256);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("產生 QR code 失敗", e);
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

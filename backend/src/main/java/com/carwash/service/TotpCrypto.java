package com.carwash.service;

import com.carwash.config.TotpProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * TOTP 密鑰的 AES-256-GCM 加解密。每次加密用隨機 IV，輸出 Base64(IV || 密文 || tag)。
 * 金鑰缺失或長度不是 32 bytes 時建構失敗（應用程式無法啟動），不會退回預設值。
 */
@Component
public class TotpCrypto {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public TotpCrypto(TotpProperties properties) {
        this.key = parseKey(properties.getEncKey());
    }

    private static SecretKeySpec parseKey(String base64) {
        if (base64 == null || base64.isBlank()) {
            throw new IllegalStateException("未設定 TOTP_ENC_KEY：請用 `openssl rand -base64 32` 產生後放進環境變數");
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("TOTP_ENC_KEY 不是有效的 Base64");
        }
        if (raw.length != 32) {
            throw new IllegalStateException("TOTP_ENC_KEY 解碼後必須剛好 32 bytes（目前 " + raw.length + " bytes）");
        }
        return new SecretKeySpec(raw, "AES");
    }

    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("TOTP 密鑰加密失敗", e);
        }
    }

    public String decrypt(String stored) {
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("TOTP 密鑰解密失敗（金鑰不符或資料損毀）");
        }
    }
}

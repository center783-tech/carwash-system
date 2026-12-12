package com.carwash.service;

import com.carwash.config.TotpProperties;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TotpCryptoTest {

    /** 測試用假金鑰（32 bytes），不是真實密鑰 */
    static final String FAKE_KEY = Base64.getEncoder().encodeToString("test-only-fake-key-not-a-secret!".getBytes());

    static TotpCrypto crypto() {
        TotpProperties props = new TotpProperties();
        props.setEncKey(FAKE_KEY);
        return new TotpCrypto(props);
    }

    @Test
    void encryptThenDecryptReturnsOriginal() {
        TotpCrypto crypto = crypto();
        String stored = crypto.encrypt("JBSWY3DPEHPK3PXP");

        assertThat(stored).doesNotContain("JBSWY3DPEHPK3PXP");
        assertThat(crypto.decrypt(stored)).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void sameSecretEncryptsToDifferentCiphertextEveryTime() {
        TotpCrypto crypto = crypto();

        assertThat(crypto.encrypt("JBSWY3DPEHPK3PXP")).isNotEqualTo(crypto.encrypt("JBSWY3DPEHPK3PXP"));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        TotpCrypto crypto = crypto();
        byte[] raw = Base64.getDecoder().decode(crypto.encrypt("JBSWY3DPEHPK3PXP"));
        raw[raw.length - 1] ^= 1;

        assertThatThrownBy(() -> crypto.decrypt(Base64.getEncoder().encodeToString(raw)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingKeyFailsToStart() {
        TotpProperties props = new TotpProperties();

        assertThatThrownBy(() -> new TotpCrypto(props))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TOTP_ENC_KEY");
        props.setEncKey("   ");
        assertThatThrownBy(() -> new TotpCrypto(props)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongKeyLengthFailsToStart() {
        TotpProperties props = new TotpProperties();
        props.setEncKey(Base64.getEncoder().encodeToString(new byte[16]));

        assertThatThrownBy(() -> new TotpCrypto(props))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void notBase64KeyFailsToStart() {
        TotpProperties props = new TotpProperties();
        props.setEncKey("這不是 base64!!");

        assertThatThrownBy(() -> new TotpCrypto(props)).isInstanceOf(IllegalStateException.class);
    }
}

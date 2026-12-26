package com.carwash.service.impl;

import com.carwash.config.LineProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class LineBotServiceImplTest {

    private static final String SECRET = "test-channel-secret";

    private LineBotServiceImpl service;

    @BeforeEach
    void setUp() {
        LineProperties props = new LineProperties();
        props.getBot().setChannelSecret(SECRET);
        service = new LineBotServiceImpl(props, null, null, null, null, new ObjectMapper());
    }

    @Test
    void verifySignature_acceptsCorrectSignature() throws Exception {
        byte[] body = "{\"destination\":\"U1\",\"events\":[]}".getBytes(StandardCharsets.UTF_8);
        assertThat(service.verifySignature(body, sign(body))).isTrue();
    }

    @Test
    void verifySignature_rejectsTamperedBodyOrMissingSignature() throws Exception {
        byte[] body = "{\"events\":[]}".getBytes(StandardCharsets.UTF_8);
        String signature = sign(body);
        byte[] tampered = "{\"events\":[1]}".getBytes(StandardCharsets.UTF_8);

        assertThat(service.verifySignature(tampered, signature)).isFalse();
        assertThat(service.verifySignature(body, null)).isFalse();
    }

    private static String sign(byte[] body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(body));
    }
}

package com.carwash.config;

import com.carwash.entity.Admin;
import com.carwash.repository.AdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityStartupCheckTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private AdminRepository adminRepository;
    private SecurityStartupCheck check;

    @BeforeEach
    void setUp() {
        adminRepository = mock(AdminRepository.class);
        check = new SecurityStartupCheck(adminRepository, encoder);
    }

    private Admin admin(String username, String password, int status) {
        return Admin.builder().id(1L).username(username).password(encoder.encode(password)).status(status).build();
    }

    @Test
    void placeholderJwtSecretIsDetected() {
        assertThat(SecurityStartupCheck.isPlaceholderSecret("dev-only-CHANGE_THIS_TO_A_RANDOM_32BYTE_SECRET_BEFORE_DEPLOY")).isTrue();
        assertThat(SecurityStartupCheck.isPlaceholderSecret("xx-change_this-xx")).isTrue();
        assertThat(SecurityStartupCheck.isPlaceholderSecret("Zm9vYmFyYmF6cXV4MTIzNDU2Nzg5MGFiY2RlZmdoaWo=")).isFalse();
        assertThat(SecurityStartupCheck.isPlaceholderSecret(null)).isFalse();
    }

    @Test
    void placeholderSecretOnlyLogsByDefault() {
        ReflectionTestUtils.setField(check, "jwtSecret", "dev-only-CHANGE_THIS");

        assertThatCode(() -> ReflectionTestUtils.invokeMethod(check, "checkJwtSecret")).doesNotThrowAnyException();
    }

    @Test
    void placeholderSecretRefusesToStartWhenConfigured() {
        ReflectionTestUtils.setField(check, "jwtSecret", "dev-only-CHANGE_THIS");
        ReflectionTestUtils.setField(check, "rejectPlaceholderSecrets", true);

        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(check, "checkJwtSecret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void realSecretPassesEvenWhenStrict() {
        ReflectionTestUtils.setField(check, "jwtSecret", "Zm9vYmFyYmF6cXV4MTIzNDU2Nzg5MGFiY2RlZmdoaWo=");
        ReflectionTestUtils.setField(check, "rejectPlaceholderSecrets", true);

        assertThatCode(() -> ReflectionTestUtils.invokeMethod(check, "checkJwtSecret")).doesNotThrowAnyException();
    }

    @Test
    void findsAdminsWithDefaultOrUsernamePassword() {
        when(adminRepository.findAll()).thenReturn(List.of(
                admin("admin", "admin", 1),
                admin("boss", "boss", 1),
                admin("manager1", "Str0ngPassw0rd!", 1),
                admin("old", "admin", 0)));

        assertThat(check.findWeakAdminUsernames()).containsExactlyInAnyOrder("admin", "boss");
    }

    @Test
    void noWeakAdminsMeansEmptyList() {
        when(adminRepository.findAll()).thenReturn(List.of(admin("manager1", "Str0ngPassw0rd!", 1)));

        assertThat(check.findWeakAdminUsernames()).isEmpty();
    }

    @Test
    void checkNeverBreaksStartupWhenDatabaseFails() {
        when(adminRepository.findAll()).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> ReflectionTestUtils.invokeMethod(check, "warnWeakAdminPasswords")).doesNotThrowAnyException();
    }
}

package com.carwash.service;

import com.carwash.entity.Admin;
import com.carwash.exception.BusinessException;
import com.carwash.repository.AdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminPasswordServiceTest {

    private static final String IP = "203.0.113.9";

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private AdminRepository adminRepository;
    private LoginAttemptService loginAttempts;
    private AdminTotpService totpService;
    private AdminPasswordService service;
    private Admin admin;

    @BeforeEach
    void setUp() {
        admin = Admin.builder().id(7L).username("boss").password(encoder.encode("OldPassw0rd")).status(1).build();
        adminRepository = mock(AdminRepository.class);
        when(adminRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(admin));
        loginAttempts = mock(LoginAttemptService.class);
        totpService = mock(AdminTotpService.class);
        service = new AdminPasswordService(adminRepository, encoder, loginAttempts, totpService, new TotpAuditLog());
    }

    @Test
    void changesPasswordWhenCurrentPasswordIsCorrect() {
        service.change(7L, "OldPassw0rd", "NewPassw0rd", null, IP);

        assertThat(encoder.matches("NewPassw0rd", admin.getPassword())).isTrue();
        assertThat(encoder.matches("OldPassw0rd", admin.getPassword())).isFalse();
        verify(adminRepository).save(admin);
    }

    @Test
    void wrongCurrentPasswordIsRejectedAndCounted() {
        assertThatThrownBy(() -> service.change(7L, "WrongPassw0rd", "NewPassw0rd", null, IP))
                .isInstanceOf(BusinessException.class).hasMessageContaining("目前密碼錯誤");

        assertThat(encoder.matches("OldPassw0rd", admin.getPassword())).isTrue();
        verify(loginAttempts).recordFailure(LoginAttemptService.SCOPE_ADMIN, "boss");
        verify(adminRepository, never()).save(any());
    }

    @Test
    void lockedAccountCannotChangePassword() {
        doThrow(new BusinessException("登入失敗次數過多，請 15 分鐘後再試"))
                .when(loginAttempts).checkNotLocked(LoginAttemptService.SCOPE_ADMIN, "boss");

        assertThatThrownBy(() -> service.change(7L, "OldPassw0rd", "NewPassw0rd", null, IP))
                .isInstanceOf(BusinessException.class).hasMessageContaining("次數過多");
        verify(adminRepository, never()).save(any());
    }

    @Test
    void secondFactorIsRequiredWhenEnabled() {
        doThrow(new BusinessException("驗證碼錯誤或已過期"))
                .when(totpService).requireSecondFactorIfEnabled(admin, "000000", IP);

        assertThatThrownBy(() -> service.change(7L, "OldPassw0rd", "NewPassw0rd", "000000", IP))
                .isInstanceOf(BusinessException.class).hasMessageContaining("驗證碼");

        assertThat(encoder.matches("OldPassw0rd", admin.getPassword())).isTrue();
        verify(adminRepository, never()).save(any());
    }

    @Test
    void newPasswordMustDifferFromCurrent() {
        assertThatThrownBy(() -> service.change(7L, "OldPassw0rd", "OldPassw0rd", null, IP))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不可與目前密碼相同");
    }
}

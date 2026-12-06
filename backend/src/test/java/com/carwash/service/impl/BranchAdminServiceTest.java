package com.carwash.service.impl;

import com.carwash.constant.AdminRole;
import com.carwash.entity.Admin;
import com.carwash.entity.Branch;
import com.carwash.exception.BusinessException;
import com.carwash.repository.AdminRepository;
import com.carwash.repository.BranchRepository;
import com.carwash.service.BranchService;
import com.carwash.service.LoginAttemptService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BranchAdminServiceTest {

    @Mock
    private AdminRepository adminRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private BranchService branchService;
    @Mock
    private BranchRepository branchRepository;

    @InjectMocks
    private AdminServiceImpl adminService;

    @Test
    void headquartersAccountHasNoBranchButOthersNeedOne() {
        when(adminRepository.findByUsername("boss")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("enc");
        when(adminRepository.save(any(Admin.class))).thenAnswer(i -> i.getArgument(0));

        Admin hq = adminService.createAccount("boss", "Pass1234", AdminRole.ADMIN, 2L);
        assertThat(hq.getBranchId()).isNull();

        assertThatThrownBy(() -> adminService.createAccount("shop", "Pass1234", AdminRole.MANAGER, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("所屬分店");
    }

    @Test
    void managerAccountIsAttachedToActiveBranch() {
        when(adminRepository.findByUsername("shop")).thenReturn(Optional.empty());
        when(branchService.requireActive(2L)).thenReturn(Branch.builder().id(2L).build());
        when(passwordEncoder.encode(any())).thenReturn("enc");
        when(adminRepository.save(any(Admin.class))).thenAnswer(i -> i.getArgument(0));

        Admin manager = adminService.createAccount("shop", "Pass1234", AdminRole.MANAGER, 2L);
        assertThat(manager.getBranchId()).isEqualTo(2L);
    }

    @Test
    void managerCannotChangeStatusOfOtherBranchAccount() {
        Admin other = Admin.builder().id(5L).username("x").password("p").role(AdminRole.STAFF).branchId(3L).build();
        when(adminRepository.findById(5L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> adminService.updateStatus(5L, 0, 1L, 2L))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(other.getStatus()).isEqualTo(1);
    }

    @Test
    void requireActiveRejectsStoppedBranch() {
        BranchServiceImpl service = new BranchServiceImpl(branchRepository);
        when(branchRepository.findById(4L)).thenReturn(Optional.of(Branch.builder().id(4L).status(0).build()));
        assertThatThrownBy(() -> service.requireActive(4L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("未營業");
    }
}

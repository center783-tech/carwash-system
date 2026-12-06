package com.carwash.security;

import com.carwash.entity.Admin;
import com.carwash.constant.AdminRole;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessGuardBranchTest {

    private static UserPrincipal admin(AdminRole role, Long branchId) {
        return UserPrincipal.fromAdmin(Admin.builder().id(9L).username("u").password("p")
                .role(role).branchId(branchId).build());
    }

    @Test
    void headquartersCanScopeToAnyBranchOrAll() {
        UserPrincipal hq = admin(AdminRole.ADMIN, null);
        assertThat(AccessGuard.scopeBranch(hq, null)).isNull();
        assertThat(AccessGuard.scopeBranch(hq, 3L)).isEqualTo(3L);
        AccessGuard.requireBranch(hq, 5L);
    }

    @Test
    void managerIsPinnedToOwnBranch() {
        UserPrincipal manager = admin(AdminRole.MANAGER, 2L);
        assertThat(AccessGuard.scopeBranch(manager, null)).isEqualTo(2L);
        assertThat(AccessGuard.scopeBranch(manager, 2L)).isEqualTo(2L);
        assertThatThrownBy(() -> AccessGuard.scopeBranch(manager, 3L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> AccessGuard.requireBranch(manager, 3L)).isInstanceOf(AccessDeniedException.class);
        AccessGuard.requireBranch(manager, 2L);
    }

    @Test
    void staffWithoutBranchIsRejected() {
        UserPrincipal staff = admin(AdminRole.STAFF, null);
        assertThatThrownBy(() -> AccessGuard.scopeBranch(staff, null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> AccessGuard.requireBranch(staff, 1L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void managerCountsAsStaff() {
        assertThat(AccessGuard.isStaff(admin(AdminRole.MANAGER, 1L))).isTrue();
        assertThat(AccessGuard.isHeadquarters(admin(AdminRole.MANAGER, 1L))).isFalse();
    }
}

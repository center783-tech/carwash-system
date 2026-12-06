package com.carwash.security;

import com.carwash.constant.SecurityConstants;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * 會員資料的存取檢查：會員本人可以；後台帳號只能看自己分店的會員（總部不受限）。
 * 會員與優惠券、車輛、預約都分店各自獨立，店長不能用會員 id 看到別間分店的資料。
 */
@Component
@RequiredArgsConstructor
public class MemberAccess {

    private final MemberRepository memberRepository;

    public void requireSelfOrStaff(Long memberId, UserPrincipal principal) {
        if (principal != null && SecurityConstants.ROLE_MEMBER.equals(principal.getRole())) {
            AccessGuard.requireSelf(memberId, principal);
            return;
        }
        if (!AccessGuard.isStaff(principal)) {
            throw new AccessDeniedException("無權限存取此資源");
        }
        Long branchId = memberRepository.findById(memberId)
                .orElseThrow(() -> ResourceNotFoundException.of("Member", memberId))
                .getBranchId();
        AccessGuard.requireBranch(principal, branchId);
    }
}

package com.carwash.security;

import com.carwash.constant.SecurityConstants;
import org.springframework.security.access.AccessDeniedException;

/**
 * 資源擁有者檢查。SecurityConfig 只能擋「角色」，擋不了「會員 A 帶會員 B 的 id」，
 * 這類 IDOR 必須在 controller 比對登入者與資料擁有者。
 * 注意 ADMIN 與 MEMBER 的 id 是各自的自增序列，數字可能相同，所以一定要連 role 一起比對。
 */
public final class AccessGuard {

    private AccessGuard() {
    }

    public static boolean isStaff(UserPrincipal principal) {
        return principal != null
                && (SecurityConstants.ROLE_ADMIN.equals(principal.getRole())
                || SecurityConstants.ROLE_MANAGER.equals(principal.getRole())
                || SecurityConstants.ROLE_STAFF.equals(principal.getRole()));
    }

    /** 總部帳號：可看全部分店 */
    public static boolean isHeadquarters(UserPrincipal principal) {
        return principal != null && SecurityConstants.ROLE_ADMIN.equals(principal.getRole());
    }

    /** 後台帳號只能操作自己所屬分店的資料；總部 ADMIN 不受限 */
    public static void requireBranch(UserPrincipal principal, Long branchId) {
        if (isHeadquarters(principal)) {
            return;
        }
        if (principal == null || principal.getBranchId() == null || !principal.getBranchId().equals(branchId)) {
            throw new AccessDeniedException("無權限存取其他分店的資料");
        }
    }

    /**
     * 後台列表要篩選的分店：總部可指定（不指定 = null = 全部）；
     * 店長與員工固定是自己的分店，指定別間會被擋。
     */
    public static Long scopeBranch(UserPrincipal principal, Long requestedBranchId) {
        if (isHeadquarters(principal)) {
            return requestedBranchId;
        }
        if (principal == null || principal.getBranchId() == null) {
            throw new AccessDeniedException("帳號沒有所屬分店");
        }
        if (requestedBranchId != null && !requestedBranchId.equals(principal.getBranchId())) {
            throw new AccessDeniedException("無權限存取其他分店的資料");
        }
        return principal.getBranchId();
    }

    /**
     * 列表／查詢要看哪間分店：會員固定自己的分店；後台依 {@link #scopeBranch}（總部不指定＝null＝全部）。
     * 用在後台與會員共用的 GET 端點。
     */
    public static Long viewBranch(UserPrincipal principal, Long requestedBranchId) {
        if (principal != null && SecurityConstants.ROLE_MEMBER.equals(principal.getRole())) {
            return principal.getBranchId();
        }
        return scopeBranch(principal, requestedBranchId);
    }

    /**
     * 公開頁面（服務項目、天氣…）要看哪間分店：未登入看指定的分店（沒指定 = 總店）；
     * 會員固定自己的分店；總部可指定，沒指定視為總店。
     */
    public static Long publicBranch(UserPrincipal principal, Long requestedBranchId) {
        if (principal == null) {
            return requestedBranchId == null ? com.carwash.entity.Branch.DEFAULT_ID : requestedBranchId;
        }
        Long branchId = viewBranch(principal, requestedBranchId);
        return branchId == null ? com.carwash.entity.Branch.DEFAULT_ID : branchId;
    }

    /**
     * 現場操作台（平板）要用哪間分店：店長與店員固定自己的分店；
     * 總部帳號登入平板時沒指定就當總店（舊版平板沒有帶分店的欄位）。
     */
    public static Long staffBranch(UserPrincipal principal, Long requestedBranchId) {
        if (isHeadquarters(principal)) {
            return requestedBranchId == null ? com.carwash.entity.Branch.DEFAULT_ID : requestedBranchId;
        }
        return scopeBranch(principal, requestedBranchId);
    }

    /** 新增資料要放進哪間分店：一定要明確；總部必須指定，店長與店員固定自己的分店 */
    public static Long writeBranch(UserPrincipal principal, Long requestedBranchId) {
        Long branchId = scopeBranch(principal, requestedBranchId);
        if (branchId == null) {
            throw new com.carwash.exception.BusinessException("請選擇分店");
        }
        return branchId;
    }

    /** 只允許會員本人 */
    public static void requireSelf(Long memberId, UserPrincipal principal) {
        if (!isSelf(memberId, principal)) {
            throw new AccessDeniedException("無權限存取此資源");
        }
    }

    /** 會員本人，或後台 ADMIN / STAFF */
    public static void requireSelfOrStaff(Long memberId, UserPrincipal principal) {
        if (!isSelf(memberId, principal) && !isStaff(principal)) {
            throw new AccessDeniedException("無權限存取此資源");
        }
    }

    private static boolean isSelf(Long memberId, UserPrincipal principal) {
        return principal != null
                && SecurityConstants.ROLE_MEMBER.equals(principal.getRole())
                && principal.getId() != null
                && principal.getId().equals(memberId);
    }
}

package com.carwash.repository;

import com.carwash.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByBranchIdAndUsername(Long branchId, String username);

    Optional<Member> findByBranchIdAndEmail(Long branchId, String email);

    boolean existsByBranchIdAndUsername(Long branchId, String username);

    boolean existsByBranchIdAndEmail(Long branchId, String email);

    Optional<Member> findByBranchIdAndLineUserId(Long branchId, String lineUserId);

    Optional<Member> findByBranchIdAndGoogleSub(Long branchId, String googleSub);

    /** 現場用電話找會員；電話沒有唯一限制，取最早註冊的那位 */
    Optional<Member> findFirstByBranchIdAndPhoneOrderByIdAsc(Long branchId, String phone);

    /** 後台會員清單：關鍵字比對帳號、姓名、電話、Email；關鍵字為空就列出全部 */
    @Query("select m from Member m where (:branchId is null or m.branchId = :branchId) and (:keyword = '' "
            + "or lower(m.username) like lower(concat('%', :keyword, '%')) "
            + "or lower(m.realName) like lower(concat('%', :keyword, '%')) "
            + "or m.phone like concat('%', :keyword, '%') "
            + "or lower(m.email) like lower(concat('%', :keyword, '%')))")
    Page<Member> search(@Param("keyword") String keyword, @Param("branchId") Long branchId, Pageable pageable);
}

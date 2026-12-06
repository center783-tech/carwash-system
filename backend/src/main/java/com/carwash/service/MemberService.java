package com.carwash.service;

import com.carwash.entity.Member;

import java.util.List;

public interface MemberService {

    /** member.branchId 要先設好（預設總店）；分店不存在或已停用會擋 */
    Member register(Member member);

    Member login(Long branchId, String username, String rawPassword);

    Member getById(Long id);

    Member updateProfile(Long id, Member updates);

    /** 寄送修改密碼用的 6 位數驗證碼到會員註冊的 Email */
    void sendPasswordChangeCode(Long id);

    void changePassword(Long id, String oldPassword, String newPassword, String verificationCode);

    List<Member> findAll();
}

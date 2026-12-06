package com.carwash.service;

import com.carwash.constant.AdminRole;
import com.carwash.entity.Admin;

import java.util.List;

public interface AdminService {

    Admin login(String username, String rawPassword);

    /** branchId 為 null 列出全部（只有總部會傳 null） */
    List<Admin> listAccounts(Long branchId);

    /** 總部 ADMIN 帳號 branchId 為 null；其他角色一定要有所屬分店 */
    Admin createAccount(String username, String rawPassword, AdminRole role, Long branchId);

    /** 啟用 / 停用帳號；不能停用自己，避免唯一的管理員把自己鎖在外面；branchScope 不為 null 時只能改該分店的帳號 */
    Admin updateStatus(Long id, Integer status, Long operatorId, Long branchScope);
}

package com.carwash.service;

import com.carwash.controller.dto.BranchRequest;
import com.carwash.entity.Branch;

import java.util.List;

public interface BranchService {

    /** 營業中的分店（公開，會員選分店用） */
    List<Branch> listActive();

    /** 全部分店含停用（後台） */
    List<Branch> listAll();

    Branch getById(Long id);

    /** 會員註冊、登入、預約用：分店不存在或已停用會丟 BusinessException；branchId 為 null 視為總店 */
    Branch requireActive(Long branchId);

    Branch create(BranchRequest req);

    Branch update(Long id, BranchRequest req);
}

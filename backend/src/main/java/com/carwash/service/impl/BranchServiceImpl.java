package com.carwash.service.impl;

import com.carwash.controller.dto.BranchRequest;
import com.carwash.entity.Branch;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.BranchRepository;
import com.carwash.service.BranchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BranchServiceImpl implements BranchService {

    private final BranchRepository branchRepository;

    @Override
    public List<Branch> listActive() {
        return branchRepository.findByStatusOrderBySortOrderAscIdAsc(1);
    }

    @Override
    public List<Branch> listAll() {
        return branchRepository.findAllByOrderBySortOrderAscIdAsc();
    }

    @Override
    public Branch getById(Long id) {
        return branchRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Branch", id));
    }

    @Override
    public Branch requireActive(Long branchId) {
        Branch branch = branchRepository.findById(branchId == null ? Branch.DEFAULT_ID : branchId)
                .orElseThrow(() -> new BusinessException("找不到這間分店"));
        if (branch.getStatus() == null || branch.getStatus() != 1) {
            throw new BusinessException("這間分店目前未營業");
        }
        return branch;
    }

    @Override
    @Transactional
    public Branch create(BranchRequest req) {
        if (req.getCode() == null || req.getCode().isBlank()) {
            throw new BusinessException("請填寫分店代碼");
        }
        if (branchRepository.existsByCode(req.getCode())) {
            throw new BusinessException("分店代碼已被使用");
        }
        return branchRepository.save(Branch.builder()
                .code(req.getCode())
                .name(req.getName().trim())
                .address(req.getAddress())
                .phone(req.getPhone())
                .status(req.getStatus() == null ? 1 : req.getStatus())
                .sortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder())
                .build());
    }

    @Override
    @Transactional
    public Branch update(Long id, BranchRequest req) {
        Branch branch = getById(id);
        if (req.getStatus() != null && req.getStatus() == 0 && Branch.DEFAULT_ID == id) {
            throw new BusinessException("總店不能停用");
        }
        branch.setName(req.getName().trim());
        branch.setAddress(req.getAddress());
        branch.setPhone(req.getPhone());
        if (req.getStatus() != null) {
            branch.setStatus(req.getStatus());
        }
        if (req.getSortOrder() != null) {
            branch.setSortOrder(req.getSortOrder());
        }
        return branch;
    }
}

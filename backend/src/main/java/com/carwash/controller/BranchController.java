package com.carwash.controller;

import com.carwash.controller.dto.BranchRequest;
import com.carwash.controller.dto.BranchResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.BranchService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "分店", description = "公開的分店列表；分店新增與修改僅限總部 ADMIN（見 SecurityConfig）")
@RestController
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;

    /** 公開：營業中的分店，會員註冊、登入、預約前選分店用 */
    @GetMapping("/api/branches")
    public ApiResponse<List<BranchResponse>> listActive() {
        return ApiResponse.success(branchService.listActive().stream().map(BranchResponse::from).toList());
    }

    @GetMapping("/api/admin/branches")
    public ApiResponse<List<BranchResponse>> listAll() {
        return ApiResponse.success(branchService.listAll().stream().map(BranchResponse::from).toList());
    }

    @PostMapping("/api/admin/branches")
    public ApiResponse<BranchResponse> create(@Valid @RequestBody BranchRequest req) {
        return ApiResponse.success("分店建立成功", BranchResponse.from(branchService.create(req)));
    }

    @PutMapping("/api/admin/branches/{id}")
    public ApiResponse<BranchResponse> update(@PathVariable Long id, @Valid @RequestBody BranchRequest req) {
        return ApiResponse.success("分店更新成功", BranchResponse.from(branchService.update(id, req)));
    }
}

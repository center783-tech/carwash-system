package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.controller.dto.CustomerLookupResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.StaffCustomerService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "現場操作台", description = "用車牌／電話查現場客人是不是會員與來店紀錄（僅限 ADMIN / STAFF，見 SecurityConfig）")
@RestController
@RequestMapping("/api/staff/customers")
@RequiredArgsConstructor
public class StaffCustomerController {

    private final StaffCustomerService customerService;

    @GetMapping("/lookup")
    public ApiResponse<CustomerLookupResponse> lookup(@RequestParam(required = false) String plate,
                                                      @RequestParam(required = false) String phone,
                                                      @RequestParam(required = false) Long branchId,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(customerService.lookup(AccessGuard.staffBranch(principal, branchId), plate, phone));
    }
}

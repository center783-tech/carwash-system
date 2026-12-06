package com.carwash.controller.dto;

import com.carwash.entity.Branch;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class BranchResponse {

    private Long id;
    private String code;
    private String name;
    private String address;
    private String phone;
    private Integer status;
    private Integer sortOrder;

    public static BranchResponse from(Branch b) {
        return new BranchResponse(b.getId(), b.getCode(), b.getName(), b.getAddress(), b.getPhone(),
                b.getStatus(), b.getSortOrder());
    }
}

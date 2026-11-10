package com.carwash.controller.dto;

import com.carwash.entity.Member;

import java.time.LocalDate;

/**
 * 現場用車牌／電話查客人：對應到的會員（沒有就全部 null）與來店紀錄。
 * visitCount 為這個車牌的現場單 + 該會員已完成的線上預約。
 */
public record CustomerLookupResponse(
        Long memberId,
        String memberName,
        String memberPhone,
        boolean lineBound,
        int availableCouponCount,
        int visitCount,
        LocalDate lastVisitDate,
        String lastServiceName) {

    public boolean found() {
        return memberId != null || visitCount > 0;
    }

    /** 會員顯示名稱：真實姓名優先，沒有就用帳號 */
    public static String displayName(Member m) {
        if (m.getRealName() != null && !m.getRealName().isBlank()) {
            return m.getRealName();
        }
        return m.getUsername();
    }
}

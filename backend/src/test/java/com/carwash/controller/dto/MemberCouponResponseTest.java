package com.carwash.controller.dto;

import com.carwash.constant.DiscountType;
import com.carwash.entity.Coupon;
import com.carwash.entity.MemberCoupon;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MemberCouponResponseTest {

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void from_includesStartDate_andKeepsExistingFields() {
        Coupon coupon = Coupon.builder().id(1L).code("NEWYEAR90")
                .discountType(DiscountType.PERCENTAGE).discountValue(new BigDecimal("90")).minAmount(BigDecimal.ZERO)
                .startDate(LocalDate.of(2027, 1, 2)).endDate(LocalDate.of(2027, 1, 31)).build();

        JsonNode json = mapper.valueToTree(MemberCouponResponse.from(
                MemberCoupon.builder().id(9L).coupon(coupon).isUsed(0).build()));

        assertThat(json.get("startDate").asText()).isEqualTo("2027-01-02");
        // 舊版前端用到的欄位名稱與格式都不能變
        assertThat(json.get("endDate").asText()).isEqualTo("2027-01-31");
        assertThat(json.get("couponCode").asText()).isEqualTo("NEWYEAR90");
        List.of("id", "discountType", "discountValue", "minAmount", "isUsed", "usedAt", "receivedAt",
                "redeemRemainingSeconds", "emailSent").forEach(name -> assertThat(json.has(name)).as(name).isTrue());
    }
}

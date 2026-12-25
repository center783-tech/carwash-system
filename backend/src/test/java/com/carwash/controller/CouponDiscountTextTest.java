package com.carwash.controller;

import com.carwash.constant.DiscountType;
import com.carwash.entity.Coupon;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** 優惠券通知信的折扣文字，要和前端 utils/coupon.js 的寫法一致 */
class CouponDiscountTextTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "PERCENTAGE | 85.00    | 85 折",
            "PERCENTAGE | 90.00    | 9 折",
            "PERCENTAGE | 87.50    | 8.75 折",
            "PERCENTAGE | 5.00     | 0.5 折",
            "PERCENTAGE | 100.00   | 不打折",
            "FIXED      | 100.00   | 折 NT$100",
            "FIXED      | 12000.00 | 折 NT$12,000"
    })
    void discountText(DiscountType type, BigDecimal value, String expected) {
        assertThat(CouponController.discountText(Coupon.builder().discountType(type).discountValue(value).build()))
                .isEqualTo(expected);
    }
}

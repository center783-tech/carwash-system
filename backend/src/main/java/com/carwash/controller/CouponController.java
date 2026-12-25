package com.carwash.controller;

import com.carwash.constant.DiscountType;
import com.carwash.controller.dto.CouponBatchIssueRequest;
import com.carwash.controller.dto.CouponBatchIssueResponse;
import com.carwash.controller.dto.CouponRequest;
import com.carwash.controller.dto.CouponResponse;
import com.carwash.controller.dto.MemberCouponResponse;
import com.carwash.entity.Coupon;
import com.carwash.response.ApiResponse;
import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import com.carwash.entity.MemberCoupon;
import com.carwash.service.CouponService;
import com.carwash.service.MailService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "優惠券", description = "優惠券建立、發放給會員、會員優惠券查詢")
@RestController
@RequestMapping("/api/coupons")
@Slf4j
@RequiredArgsConstructor
public class CouponController {

    private final com.carwash.security.MemberAccess memberAccess;

    private final CouponService couponService;
    private final MailService mailService;

    /** 前端網址，通知信裡的連結用；正式環境請設定 APP_BASE_URL */
    @Value("${app.base-url:http://localhost:5300/carwash}")
    private String appBaseUrl;

    @PostMapping
    public ApiResponse<CouponResponse> create(@Valid @RequestBody CouponRequest req,
                                              @AuthenticationPrincipal UserPrincipal principal) {
        Coupon coupon = Coupon.builder()
                .branchId(AccessGuard.writeBranch(principal, req.getBranchId()))
                .code(req.getCode())
                .discountType(req.getDiscountType())
                .discountValue(req.getDiscountValue())
                .minAmount(req.getMinAmount())
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .usageLimit(req.getUsageLimit())
                .build();
        return ApiResponse.success("優惠券建立成功", CouponResponse.from(couponService.create(coupon)));
    }

    @GetMapping
    public ApiResponse<List<CouponResponse>> listActive(@RequestParam(required = false) Long branchId,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(couponService.listActive(AccessGuard.viewBranch(principal, branchId)).stream()
                .map(CouponResponse::from).collect(Collectors.toList()));
    }

    @PostMapping("/{couponId}/issue")
    public ApiResponse<MemberCouponResponse> issueToMember(@PathVariable Long couponId, @RequestParam Long memberId,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        MemberCoupon memberCoupon = couponService.issueToMember(memberId, couponId, AccessGuard.scopeBranch(principal, null));
        MemberCouponResponse response = MemberCouponResponse.from(memberCoupon);
        response.setEmailSent(notifyMember(memberCoupon));
        return ApiResponse.success("發放成功", response);
    }

    /** 後台勾選多位會員一次發放；某位會員寄信失敗不影響其他人，結果回報成功與寄信失敗人數 */
    @PostMapping("/{couponId}/issue-batch")
    public ApiResponse<CouponBatchIssueResponse> issueToMembers(
            @PathVariable Long couponId, @Valid @RequestBody CouponBatchIssueRequest req,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long branchScope = AccessGuard.scopeBranch(principal, null);
        int issued = 0;
        int emailFailed = 0;
        for (Long memberId : req.getMemberIds().stream().distinct().toList()) {
            MemberCoupon memberCoupon = couponService.issueToMember(memberId, couponId, branchScope);
            issued++;
            if (!notifyMember(memberCoupon)) emailFailed++;
        }
        return ApiResponse.success("發放完成", new CouponBatchIssueResponse(issued, emailFailed));
    }

    /** 寄通知信給會員；寄信失敗不影響已完成的發放，只回傳是否成功讓後台提示 */
    private boolean notifyMember(MemberCoupon memberCoupon) {
        var member = memberCoupon.getMember();
        var coupon = memberCoupon.getCoupon();
        // LINE 自動建立的會員沒有 Email，券照發，只是不寄通知信
        if (member.getEmail() == null || member.getEmail().isBlank()) {
            return false;
        }
        String name = member.getRealName() != null && !member.getRealName().isBlank()
                ? member.getRealName() : member.getUsername();
        boolean hasThreshold = coupon.getMinAmount() != null && coupon.getMinAmount().signum() > 0;
        String threshold = hasThreshold
                ? "最低消費 NT$" + coupon.getMinAmount().stripTrailingZeros().toPlainString() : "無最低消費";
        try {
            mailService.sendEmail(member.getEmail(), "【洗車預約系統】您收到一張優惠券",
                    name + " 您好，\n\n我們為您發放了一張優惠券：\n\n"
                            + "優惠券代碼：" + coupon.getCode() + "\n"
                            + "優惠內容：" + discountText(coupon) + "\n"
                            + "使用門檻：" + threshold + "\n"
                            + "有效期限：" + coupon.getEndDate() + "\n\n"
                            + "登入後在「我的優惠券」即可查看，預約時選擇使用，也可以到店出示。\n\n"
                            + "查看並使用優惠券：" + couponUrl() + "\n"
                            + "立即預約：" + baseUrl() + "/reservations/create");
            return true;
        } catch (MailException e) {
            log.warn("Coupon notification mail failed. memberId={}, couponId={}", member.getId(), coupon.getId(), e);
            return false;
        }
    }

    /** 折扣文字，寫法和前端 utils/coupon.js 一致：85 → 85 折、90 → 9 折、折 NT$100 */
    static String discountText(Coupon coupon) {
        BigDecimal value = coupon.getDiscountValue();
        if (coupon.getDiscountType() == DiscountType.FIXED) {
            return "折 NT$" + new DecimalFormat("#,##0.##").format(value);
        }
        if (value.compareTo(BigDecimal.valueOf(100)) >= 0) {
            return "不打折";
        }
        boolean twoDigits = value.stripTrailingZeros().scale() == 0 && value.compareTo(BigDecimal.TEN) > 0;
        return (twoDigits ? value : value.movePointLeft(1)).stripTrailingZeros().toPlainString() + " 折";
    }

    /** 會員到店出示優惠券：開始 10 分鐘倒數，時間到自動變成已使用 */
    @PostMapping("/member-coupons/{memberCouponId}/redeem")
    public ApiResponse<MemberCouponResponse> redeem(@PathVariable Long memberCouponId, @RequestParam Long memberId,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireSelf(memberId, principal);
        return ApiResponse.success(MemberCouponResponse.from(couponService.startRedeem(memberCouponId, memberId)));
    }

    private String baseUrl() {
        return appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
    }

    private String couponUrl() {
        return baseUrl() + "/coupons";
    }

    @GetMapping("/member/{memberId}")
    public ApiResponse<List<MemberCouponResponse>> listMemberCoupons(@PathVariable Long memberId,
                                                                     @AuthenticationPrincipal UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(memberId, principal);
        return ApiResponse.success(couponService.listMemberCoupons(memberId).stream()
                .map(MemberCouponResponse::from).collect(Collectors.toList()));
    }
}

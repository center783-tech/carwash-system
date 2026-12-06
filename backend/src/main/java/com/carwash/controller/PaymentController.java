package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.service.ReservationService;
import com.carwash.constant.PaymentMethod;
import com.carwash.controller.dto.LinePayRequestResponse;
import com.carwash.controller.dto.LinePayStatusResponse;
import com.carwash.controller.dto.NewebPayPaymentFormResponse;
import com.carwash.controller.dto.NewebPayTradeQueryResponse;
import com.carwash.controller.dto.PaymentResponse;
import com.carwash.response.ApiResponse;
import com.carwash.security.UserPrincipal;
import com.carwash.service.LinePayService;
import com.carwash.service.NewebPayService;
import com.carwash.service.PaymentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "付款", description = "建立付款單、金流回呼、付款紀錄查詢")
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final ReservationService reservationService;
    private final com.carwash.security.MemberAccess memberAccess;

    private final PaymentService paymentService;
    private final NewebPayService newebPayService;
    private final LinePayService linePayService;

    /** 付款完成後把使用者導回前端的預約列表 */
    @Value("${app.base-url:http://localhost:5300/carwash}")
    private String appBaseUrl;

    /** 預約屬於登入的會員本人，或後台帳號操作自己分店的預約 */
    private void guardReservation(Long reservationId, UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(reservationService.getById(reservationId).getMember().getId(), principal);
    }

    @PostMapping
    public ApiResponse<PaymentResponse> create(@RequestParam Long reservationId, @RequestParam PaymentMethod method,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        guardReservation(reservationId, principal);
        return ApiResponse.success("付款單建立成功",
                PaymentResponse.from(paymentService.createPayment(reservationId, method)));
    }

    /** 後台手動標記付款（例如現金收款），僅限 ADMIN / STAFF（見 SecurityConfig） */
    @PostMapping("/callback/success")
    public ApiResponse<PaymentResponse> callbackSuccess(@RequestParam String transactionNo,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, paymentService.branchOfTransaction(transactionNo));
        return ApiResponse.success("付款成功", PaymentResponse.from(paymentService.markPaid(transactionNo)));
    }

    @PostMapping("/callback/fail")
    public ApiResponse<PaymentResponse> callbackFail(@RequestParam String transactionNo,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, paymentService.branchOfTransaction(transactionNo));
        return ApiResponse.success("付款失敗", PaymentResponse.from(paymentService.markFailed(transactionNo)));
    }

    @GetMapping("/reservation/{reservationId}")
    public ApiResponse<List<PaymentResponse>> listByReservation(@PathVariable Long reservationId,
                                                                @AuthenticationPrincipal UserPrincipal principal) {
        guardReservation(reservationId, principal);
        return ApiResponse.success(paymentService.listByReservation(reservationId).stream()
                .map(PaymentResponse::from).collect(Collectors.toList()));
    }

    /**
     * 建立藍新付款單（method：目前只支援 CREDIT_CARD 信用卡），回傳 MPG 表單欄位。
     * 前端拿到後，建立隱藏表單 POST（MerchantID、TradeInfo、TradeSha、Version）到 gatewayUrl 即可跳轉刷卡頁。
     */
    @PostMapping("/reservations/{reservationId}/newebpay/form")
    public ApiResponse<NewebPayPaymentFormResponse> createNewebPayForm(
            @PathVariable Long reservationId,
            @RequestParam(defaultValue = "CREDIT_CARD") PaymentMethod method,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(newebPayService.createPaymentForm(reservationId, principal.getId(), method));
    }

    /** 會員選擇「現場付現」：建立現金付款單（未收款），到場後由店家收款 */
    @PostMapping("/reservations/{reservationId}/cash")
    public ApiResponse<PaymentResponse> chooseCash(@PathVariable Long reservationId,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("已選擇現場付現",
                PaymentResponse.from(paymentService.createCashPayment(reservationId, principal.getId())));
    }

    /** 後台現場收到現金：標記已付款並確認預約，僅限 ADMIN / STAFF（見 SecurityConfig） */
    @PostMapping("/reservations/{reservationId}/cash/collect")
    public ApiResponse<PaymentResponse> collectCash(@PathVariable Long reservationId,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        guardReservation(reservationId, principal);
        return ApiResponse.success("已收款",
                PaymentResponse.from(paymentService.collectCash(reservationId)));
    }

    /** 主動向藍新查詢單筆交易（NotifyURL 沒收到時的備援） */
    @GetMapping("/newebpay/query/{paymentId}")
    public ApiResponse<NewebPayTradeQueryResponse> queryNewebPayTrade(
            @PathVariable Long paymentId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(newebPayService.queryPaymentStatus(paymentId, principal.getId()));
    }

    /** 補查目前登入會員逾時仍未付款的藍新付款單 */
    @GetMapping("/newebpay/query-pending")
    public ApiResponse<List<NewebPayTradeQueryResponse>> queryStalePendingTrades(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(newebPayService.queryStalePendingPayments(principal.getId()));
    }

    /**
     * 藍新 NotifyURL：付款結果以此為準（公開端點，靠 TradeSha 驗證來源）。
     * 處理成功回 200 "OK"；驗證或處理失敗會回 400，藍新會稍後重送。
     */
    @PostMapping(value = "/newebpay/notify", consumes = "application/x-www-form-urlencoded")
    public ResponseEntity<String> newebPayNotify(@RequestBody String rawBody) {
        newebPayService.handleNotify(rawBody);
        return ResponseEntity.ok("OK");
    }

    /**
     * 藍新 ReturnURL：使用者付款完成後瀏覽器被導回的入口（藍新用 POST）。
     * 這裡不更新付款狀態，只負責導回前端預約列表；付款結果以 NotifyURL 或交易查詢為準。
     */
    @RequestMapping(value = "/newebpay/return", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Void> returnFromNewebPay() {
        // 用 303 讓瀏覽器把 POST 改成 GET 再導向
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .header(HttpHeaders.LOCATION, URI.create(appBaseUrl + "/reservations?payment=newebpay").toString())
                .build();
    }

    /** 建立 LINE Pay 付款，回傳付款頁網址；前端把瀏覽器導到 paymentUrl（手機可用 appPaymentUrl 開 LINE App） */
    @PostMapping("/reservations/{reservationId}/linepay/request")
    public ApiResponse<LinePayRequestResponse> requestLinePay(@PathVariable Long reservationId,
                                                              @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(linePayService.requestPayment(reservationId, principal.getId()));
    }

    /**
     * LINE Pay confirmUrl：使用者授權後瀏覽器被導回（GET，LINE Pay 會帶 transactionId、orderId）。
     * 在這裡呼叫 Confirm API 完成扣款，再導回前端預約列表。
     */
    @GetMapping("/linepay/confirm")
    public ResponseEntity<Void> confirmLinePay(@RequestParam(required = false) String transactionId,
                                               @RequestParam(required = false) String orderId) {
        boolean paid;
        try {
            paid = linePayService.confirm(transactionId, orderId);
        } catch (Exception e) {
            paid = false; // 連不上 LINE Pay 等狀況也要把使用者導回網站，之後可用查詢 API 補查
        }
        return redirectToReservations("linepay&result=" + (paid ? "success" : "fail"));
    }

    /** LINE Pay cancelUrl：使用者在付款頁按取消（order 是建立付款時自己帶的 orderId） */
    @GetMapping("/linepay/cancel")
    public ResponseEntity<Void> cancelLinePay(@RequestParam(required = false) String order) {
        linePayService.cancel(order);
        return redirectToReservations("linepay&result=cancel");
    }

    /** 向 LINE Pay 查詢付款狀態並同步（已授權但沒 Confirm 的會補扣款） */
    @GetMapping("/linepay/query/{paymentId}")
    public ApiResponse<LinePayStatusResponse> queryLinePay(@PathVariable Long paymentId,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(linePayService.queryPaymentStatus(paymentId, principal.getId()));
    }

    private ResponseEntity<Void> redirectToReservations(String payment) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .header(HttpHeaders.LOCATION, URI.create(appBaseUrl + "/reservations?payment=" + payment).toString())
                .build();
    }
}

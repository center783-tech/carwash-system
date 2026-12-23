package com.carwash.security;

import com.carwash.constant.AdminRole;
import com.carwash.constant.PaymentMethod;
import com.carwash.constant.PaymentProviders;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Admin;
import com.carwash.entity.Employee;
import com.carwash.entity.Member;
import com.carwash.entity.Payment;
import com.carwash.entity.Reservation;
import com.carwash.entity.Vehicle;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.PaymentRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.VehicleRepository;
import com.carwash.service.LinePayService;
import com.carwash.service.MailService;
import com.carwash.service.NewebPayService;
import com.carwash.service.ReservationService;
import com.carwash.service.StoreCancelOperator;
import com.carwash.service.UnpaidReservationScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 會員自行取消的 2 小時期限、取消通知信，以及取消紀錄（誰、何時、從哪裡取消）。走真正的 Security、交易與資料庫；
 * 金流與寄信都是 mock，不會連到真實服務。時鐘固定，不受執行時間影響。
 */
@SpringBootTest
class ReservationCancelIntegrationTest extends AbstractAdminTotpIntegrationTest {

    private static final StoreCancelOperator OPERATOR = new StoreCancelOperator(1L, "staff", null);

    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final LocalDateTime START = LocalDateTime.of(2027, 3, 10, 14, 0);
    /** 刻意寫死，不引用 SelfCancelPolicy：規則被改掉時測試要失敗 */
    private static final int DEADLINE_HOURS = 2;
    private static final String EMAIL = "cancel-test@example.invalid";

    @MockitoBean Clock clock;
    @MockitoBean MailService mailService;
    @MockitoBean NewebPayService newebPayService;
    @MockitoBean LinePayService linePayService;

    @Autowired ReservationService reservationService;
    @Autowired UnpaidReservationScheduler scheduler;
    @Autowired MemberRepository memberRepository;
    @Autowired VehicleRepository vehicleRepository;
    @Autowired ServiceItemRepository serviceItemRepository;
    @Autowired ReservationRepository reservationRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired EmployeeRepository employeeRepository;
    @Autowired JwtTokenProvider jwtTokenProvider;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired JdbcTemplate db;

    private Member member;
    private Vehicle vehicle;
    private Reservation reservation;
    private final List<Long> createdEmployeeIds = new ArrayList<>();

    @BeforeEach
    void setUpReservation() {
        when(clock.getZone()).thenReturn(TAIPEI);
        now(START.minusDays(1));
        member = memberRepository.save(Member.builder()
                .username("it_cancel_" + UUID.randomUUID().toString().substring(0, 8))
                .password("x").phone("0912345678").realName("王小明").email(EMAIL).build());
        vehicle = vehicleRepository.save(Vehicle.builder().member(member).plateNumber("CXL-1234").build());
        reservation = newReservation(START);
    }

    @AfterEach
    void cleanUpReservation() {
        db.update("delete p from payments p join reservations r on r.id = p.reservation_id where r.member_id = ?", member.getId());
        db.update("delete from reservations where member_id = ?", member.getId());
        db.update("delete from vehicles where id = ?", vehicle.getId());
        db.update("delete from members where id = ?", member.getId());
        createdEmployeeIds.forEach(id -> db.update("delete from employees where id = ?", id));
    }

    // ------------------------------------------------------------------ 2 小時期限

    @Test
    void member_moreThan2Hours_canCancel() throws Exception {
        now(START.minusHours(DEADLINE_HOURS).minusSeconds(1));
        memberCancels().andExpect(status().isOk());
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    void member_exactly2Hours_canCancel() throws Exception {
        now(START.minusHours(DEADLINE_HOURS));
        memberCancels().andExpect(status().isOk());
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    void member_justUnder2Hours_rejectedWithoutRefundOrMail() throws Exception {
        Payment payment = paidByCard();
        now(START.minusHours(DEADLINE_HOURS).plusSeconds(1));

        assertRejected("2 小時", payment);
    }

    @Test
    void member_alreadyStarted_rejectedWithoutRefundOrMail() throws Exception {
        Payment payment = paidByCard();
        for (LocalDateTime t : List.of(START, START.plusMinutes(30), START.plusDays(2))) {
            now(t);
            assertRejected("已開始", payment);
        }
    }

    /** 店家已開始服務（比預約時間早）也算已開始 */
    @Test
    void member_inProgress_rejected() throws Exception {
        Payment payment = paidByCard();
        db.update("update reservations set status = 'IN_PROGRESS' where id = ?", reservation.getId());

        memberCancels().andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("已開始")));

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.IN_PROGRESS);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
    }

    /** 凌晨的預約，期限落在前一天晚上 */
    @Test
    void member_deadlineOnPreviousDay() throws Exception {
        LocalDateTime start = LocalDateTime.of(2027, 3, 11, 1, 0);
        reservation = newReservation(start);
        now(LocalDateTime.of(2027, 3, 10, 23, 0, 1));
        memberCancels().andExpect(status().isBadRequest());
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);

        now(LocalDateTime.of(2027, 3, 10, 23, 0));
        memberCancels().andExpect(status().isOk());
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @ParameterizedTest
    @EnumSource(value = AdminRole.class, names = {"STAFF", "MANAGER", "ADMIN"})
    void backoffice_isNotLimited(AdminRole role) throws Exception {
        Payment payment = paidByCard();
        now(START.plusMinutes(10));

        cancelAs(UserPrincipal.fromAdmin(createAdmin(role))).andExpect(status().isOk());

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
        verify(newebPayService).refundCreditCard(any());
    }

    @ParameterizedTest
    @EnumSource(value = AdminRole.class, names = {"STAFF", "MANAGER"})
    void backoffice_otherBranch_forbidden(AdminRole role) throws Exception {
        Payment payment = paidByCard();
        db.update("insert into branches (code, name) values ('it-cancel', '取消測試分店')");
        Long otherBranch = db.queryForObject("select max(id) from branches", Long.class);
        try {
            var admin = createAdmin(role);
            db.update("update admins set branch_id = ? where id = ?", otherBranch, admin.getId());
            admin.setBranchId(otherBranch);

            cancelAs(UserPrincipal.fromAdmin(admin)).andExpect(status().isForbidden());

            assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
            assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
            verify(newebPayService, never()).refundCreditCard(any());
            noMail();

            // 會員屬於那間分店、預約卻在總店時，仍以預約的分店為準
            db.update("update members set branch_id = ? where id = ?", otherBranch, member.getId());
            cancelAs(UserPrincipal.fromAdmin(admin)).andExpect(status().isForbidden());
            assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        } finally {
            db.update("update members set branch_id = 1 where id = ?", member.getId());
            db.update("update admins set branch_id = 1 where branch_id = ?", otherBranch);
            db.update("delete from branches where id = ?", otherBranch);
        }
    }

    @Test
    void employee_forbidden() throws Exception {
        cancelAs(UserPrincipal.fromAdmin(createAdmin(AdminRole.EMPLOYEE))).andExpect(status().isForbidden());
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
    }

    /** 後台確認視窗的退款說明看這兩個金額，要和取消時實際會不會線上退款一致 */
    @Test
    void response_refundAmountsMatchActualRefund() throws Exception {
        paidByCard();
        payment(PaymentMethod.LINE_PAY, PaymentProviders.LINE_PAY, PaymentStatus.PAID);
        payment(PaymentMethod.CASH, null, PaymentStatus.PAID);
        payment(PaymentMethod.CREDIT_CARD, null, PaymentStatus.PAID); // 沒有金流商，系統無法退款
        payment(PaymentMethod.CREDIT_CARD, PaymentProviders.NEWEBPAY, PaymentStatus.FAILED);
        UserPrincipal staff = UserPrincipal.fromAdmin(createAdmin(AdminRole.STAFF));

        mvc.perform(get("/api/reservations/" + reservation.getId())
                        .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(staff)))
                .andExpect(jsonPath("$.data.autoRefundAmount").value(1000.0))
                .andExpect(jsonPath("$.data.manualRefundAmount").value(1000.0));
        cancelAs(staff).andExpect(status().isOk());

        verify(newebPayService, times(1)).refundCreditCard(any());
        verify(linePayService, times(1)).refund(any());
    }

    @Test
    void unpaidTimeout_isNotLimited() {
        overdueUnpaid();
        now(START.minusMinutes(30));

        runScheduler();

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    /** 付款前提醒與按鈕顯示都看這個值，邊界要和取消規則一致 */
    @Test
    void responses_exposeDeadlineByServerTime() throws Exception {
        String token = "Bearer " + jwtTokenProvider.generateToken(UserPrincipal.fromMember(member));
        for (boolean closed : new boolean[]{false, true}) {
            now(START.minusHours(DEADLINE_HOURS).plusSeconds(closed ? 1 : 0));
            mvc.perform(get("/api/reservations/" + reservation.getId()).header("Authorization", token))
                    .andExpect(jsonPath("$.data.selfCancelClosed").value(closed))
                    .andExpect(jsonPath("$.data.selfCancelHours").value(DEADLINE_HOURS));
            mvc.perform(get("/api/reservations/member/" + member.getId()).header("Authorization", token))
                    .andExpect(jsonPath("$.data.content[0].selfCancelClosed").value(closed));
        }
        mvc.perform(get("/api/reservations/self-cancel-policy").header("Authorization", token))
                .andExpect(jsonPath("$.data.hours").value(DEADLINE_HOURS));
    }

    // ------------------------------------------------------------------ 取消通知信

    @Test
    void memberCancel_paid_mailsOnceWithRefund() throws Exception {
        paidByCard();

        memberCancels().andExpect(status().isOk());
        memberCancels().andExpect(status().isOk()); // 重複按取消

        assertThat(onlyMail()).contains("客人取消").contains("已退款").contains("NT$500")
                .contains("預約編號：" + reservation.getId()).contains("2027/03/10").contains("14:00")
                .contains("分店：").contains("服務項目：");
        verify(newebPayService, times(1)).refundCreditCard(any());
    }

    @Test
    void storeCancel_unpaid_mailsWithoutRefundText() throws Exception {
        cancelAs(UserPrincipal.fromAdmin(createAdmin(AdminRole.STAFF))).andExpect(status().isOk());
        memberCancels().andExpect(status().isOk());

        assertThat(onlyMail()).contains("店家取消").doesNotContain("退款");
    }

    @Test
    void storeCancel_paidCash_mailDoesNotClaimRefunded() throws Exception {
        payment(PaymentMethod.CASH, null, PaymentStatus.PAID);

        cancelAs(UserPrincipal.fromAdmin(createAdmin(AdminRole.STAFF))).andExpect(status().isOk());

        assertThat(onlyMail()).contains("尚未退款").doesNotContain("已退款");
    }

    @Test
    void unpaidTimeout_mailsOnceEvenIfSchedulerRunsAgain() {
        overdueUnpaid();

        runScheduler();
        runScheduler();
        reservationService.cancelIfStillUnpaid(reservation.getId());

        assertThat(onlyMail()).contains("逾時未付款").doesNotContain("退款");
    }

    @Test
    void concurrentCancels_mailAndRefundOnce() throws Exception {
        paidByCard();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Callable<Integer> cancel = () -> memberCancels().andReturn().getResponse().getStatus();
            for (var f : pool.invokeAll(List.of(cancel, cancel, cancel, cancel))) {
                assertThat(f.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }

        onlyMail();
        verify(newebPayService, times(1)).refundCreditCard(any());
    }

    @Test
    void mailFailure_stillCancelsAndRefunds() throws Exception {
        Payment payment = paidByCard();
        doThrow(new RuntimeException("smtp down")).when(mailService).sendEmail(anyString(), anyString(), anyString());

        memberCancels().andExpect(status().isOk());

        verify(mailService, timeout(3000)).sendEmail(eq(EMAIL), anyString(), anyString());
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.REFUNDED);
    }

    /** 寄信很慢時，取消要立刻完成，資料鎖也已放開 */
    @Test
    void slowMail_doesNotBlockCancelOrHoldLock() throws Exception {
        var release = new java.util.concurrent.CountDownLatch(1);
        doAnswer(inv -> release.await(20, java.util.concurrent.TimeUnit.SECONDS))
                .when(mailService).sendEmail(anyString(), anyString(), anyString());
        try {
            memberCancels().andExpect(status().isOk());
            verify(mailService, timeout(3000)).sendEmail(eq(EMAIL), anyString(), anyString());
            assertThat(release.getCount()).isEqualTo(1); // 信還卡著，取消已經回應
            // 拿得到列鎖（NOWAIT：拿不到會立刻丟例外）
            db.queryForList("select id from reservations where id = ? for update nowait", reservation.getId());
        } finally {
            release.countDown();
        }
    }

    @Test
    void rollback_doesNotMail() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.executeWithoutResult(s -> {
            reservationService.cancel(reservation.getId(), OPERATOR);
            s.setRollbackOnly();
        });

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        noMail();
    }

    @Test
    void refundFailure_keepsReservationAndDoesNotMail() throws Exception {
        paidByCard();
        doThrow(new com.carwash.exception.BusinessException("信用卡退款失敗")).when(newebPayService).refundCreditCard(any());

        memberCancels().andExpect(status().isBadRequest());

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        noMail();
    }

    @Test
    void memberWithoutEmail_cancelsWithoutMail() throws Exception {
        db.update("update members set email = null where id = ?", member.getId());

        memberCancels().andExpect(status().isOk());

        assertThat(reservationStatus()).isEqualTo(ReservationStatus.CANCELLED);
        noMail();
    }

    // ------------------------------------------------------------------ 取消紀錄

    private static final String[] RECORD_FIELDS =
            {"cancelledAt", "cancelSource", "cancelledByAccountName", "cancelledByEmployeeName"};

    @Test
    void record_webCancel_hasAccountOnly() throws Exception {
        Admin staff = createAdmin(AdminRole.STAFF);

        cancelAs(UserPrincipal.fromAdmin(staff)).andExpect(status().isOk());

        assertRecord(staff, "2027-03-09T14:00:00", "STORE", staff.getUsername(), null);
    }

    @Test
    void record_tabletCancel_hasAccountAndEmployee() throws Exception {
        Admin staff = createAdmin(AdminRole.STAFF);
        long employeeId = newEmployee("小李", 1L, 1);

        cancelAs(UserPrincipal.fromAdmin(staff), operatorBody(employeeId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cancelledByAccountName").value(staff.getUsername()))
                .andExpect(jsonPath("$.data.cancelledByEmployeeName").value("小李"));

        assertRecord(staff, "2027-03-09T14:00:00", "STORE", staff.getUsername(), "小李");
        // 後台預約管理的列表也看得到
        mvc.perform(get("/api/reservations/by-date-range").param("startDate", "2027-03-10").param("endDate", "2027-03-10")
                        .header("Authorization", bearer(UserPrincipal.fromAdmin(staff))))
                .andExpect(jsonPath("$.data[?(@.id == " + reservation.getId() + ")].cancelledByEmployeeName").value("小李"));
    }

    /** 總部帳號沒有分店：員工要屬於「預約」的分店 */
    @Test
    void record_headquarters_employeeOfReservationBranch() throws Exception {
        Admin admin = createAdmin(AdminRole.ADMIN);

        cancelAs(UserPrincipal.fromAdmin(admin), operatorBody(newEmployee("小李", 1L, 1))).andExpect(status().isOk());

        assertRecord(admin, "2027-03-09T14:00:00", "STORE", admin.getUsername(), "小李");
    }

    @Test
    void operator_otherBranchInactiveOrMissing_rejectedBeforeRefund() throws Exception {
        Payment payment = paidByCard();
        db.update("insert into branches (code, name) values ('it-cancel', '取消測試分店')");
        Long otherBranch = db.queryForObject("select max(id) from branches", Long.class);
        try {
            long outsider = newEmployee("別店員工", otherBranch, 1);
            long resigned = newEmployee("離職員工", 1L, 0);
            for (AdminRole role : List.of(AdminRole.STAFF, AdminRole.ADMIN)) {
                UserPrincipal principal = UserPrincipal.fromAdmin(createAdmin(role));
                for (long id : new long[]{outsider, resigned, Long.MAX_VALUE}) {
                    cancelAs(principal, operatorBody(id)).andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.message", containsString("操作人")));
                }
            }

            assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
            assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
            verify(newebPayService, never()).refundCreditCard(any());
            noMail();
            assertRecord(createAdmin(AdminRole.STAFF), null, null, null, null);
        } finally {
            db.update("delete from employees where branch_id = ?", otherBranch);
            db.update("delete from branches where id = ?", otherBranch);
        }
    }

    /** 舊版平板不帶 body；舊版網頁的 axios 送空 body，但 Content-Type 是 x-www-form-urlencoded */
    @ParameterizedTest
    @ValueSource(strings = {"none", "form", "form-charset", "{}", "{\"operatedByEmployeeId\":null}"})
    void operator_omitted_stillCancels(String body) throws Exception {
        Admin staff = createAdmin(AdminRole.STAFF);
        var request = put("/api/reservations/" + reservation.getId() + "/cancel")
                .header("Authorization", bearer(UserPrincipal.fromAdmin(staff)));
        switch (body) {
            case "none" -> { }
            case "form" -> request.contentType(MediaType.APPLICATION_FORM_URLENCODED);
            case "form-charset" -> request.contentType("application/x-www-form-urlencoded;charset=UTF-8").content("");
            default -> request.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        mvc.perform(request).andExpect(status().isOk());

        assertRecord(staff, "2027-03-09T14:00:00", "STORE", staff.getUsername(), null);
    }

    @Test
    void record_repeatedCancel_keepsFirst() throws Exception {
        Admin first = createAdmin(AdminRole.STAFF);
        Admin second = createAdmin(AdminRole.MANAGER);
        cancelAs(UserPrincipal.fromAdmin(first), operatorBody(newEmployee("小李", 1L, 1))).andExpect(status().isOk());

        now(START.minusHours(3));
        cancelAs(UserPrincipal.fromAdmin(second), operatorBody(newEmployee("小王", 1L, 1))).andExpect(status().isOk());
        memberCancels().andExpect(status().isOk());
        reservationService.cancelIfStillUnpaid(reservation.getId());

        assertRecord(first, "2027-03-09T14:00:00", "STORE", first.getUsername(), "小李");
    }

    /** 會員自己帶 operatedByEmployeeId 也不採用 */
    @Test
    void record_memberCancel_hasSourceAndTimeOnly() throws Exception {
        cancelAs(UserPrincipal.fromMember(member), operatorBody(newEmployee("小李", 1L, 1))).andExpect(status().isOk());

        assertRecord(createAdmin(AdminRole.STAFF), "2027-03-09T14:00:00", "MEMBER", null, null);
    }

    @Test
    void record_unpaidTimeout_hasSourceAndTimeOnly() throws Exception {
        overdueUnpaid();

        runScheduler();

        assertRecord(createAdmin(AdminRole.STAFF), "2027-03-09T14:00:00", "UNPAID_TIMEOUT", null, null);
    }

    @Test
    void record_isHiddenFromMember() throws Exception {
        Admin staff = createAdmin(AdminRole.STAFF);
        cancelAs(UserPrincipal.fromAdmin(staff), operatorBody(newEmployee("操作員工甲", 1L, 1))).andExpect(status().isOk());

        UserPrincipal self = UserPrincipal.fromMember(member);
        List<ResultActions> responses = List.of(
                mvc.perform(get("/api/reservations/" + reservation.getId()).header("Authorization", bearer(self))),
                mvc.perform(get("/api/reservations/member/" + member.getId()).header("Authorization", bearer(self))),
                memberCancels());
        for (ResultActions response : responses) {
            String json = response.andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertThat(json).contains("CXL-1234").doesNotContain(staff.getUsername()).doesNotContain("操作員工甲");
            assertThat(json).doesNotContain("\"STORE\"").doesNotContain("2027-03-09");
        }
        // 同一個列表，後台看得到
        mvc.perform(get("/api/reservations/member/" + member.getId())
                        .header("Authorization", bearer(UserPrincipal.fromAdmin(staff))))
                .andExpect(jsonPath("$.data.content[0].cancelledByAccountName").value(staff.getUsername()));
    }

    /** 帳號、員工之後改名、停用、刪除，都不影響紀錄，也不影響再按一次取消 */
    @Test
    void record_survivesOperatorRemoval() throws Exception {
        Admin staff = createAdmin(AdminRole.STAFF);
        Admin viewer = createAdmin(AdminRole.MANAGER);
        long employeeId = newEmployee("小李", 1L, 1);
        cancelAs(UserPrincipal.fromAdmin(staff), operatorBody(employeeId)).andExpect(status().isOk());

        db.update("update employees set status = 0, name = '改名' where id = ?", employeeId);
        assertRecord(viewer, "2027-03-09T14:00:00", "STORE", staff.getUsername(), "小李");
        db.update("delete from employees where id = ?", employeeId);
        db.update("delete from admins where id = ?", staff.getId());
        assertRecord(viewer, "2027-03-09T14:00:00", "STORE", staff.getUsername(), "小李");
        cancelAs(UserPrincipal.fromAdmin(viewer), operatorBody(employeeId)).andExpect(status().isOk());
    }

    /** 退款失敗整筆回滾，不留紀錄 */
    @Test
    void record_rolledBackWithCancel() throws Exception {
        paidByCard();
        doThrow(new com.carwash.exception.BusinessException("信用卡退款失敗")).when(newebPayService).refundCreditCard(any());
        Admin staff = createAdmin(AdminRole.STAFF);

        cancelAs(UserPrincipal.fromAdmin(staff), operatorBody(newEmployee("小李", 1L, 1))).andExpect(status().isBadRequest());

        assertRecord(staff, null, null, null, null);
    }

    /** 這個功能上線前取消的舊資料 */
    @Test
    void record_legacyCancelled_isNull() throws Exception {
        db.update("update reservations set status = 'CANCELLED' where id = ?", reservation.getId());

        assertRecord(createAdmin(AdminRole.STAFF), null, null, null, null);
    }

    // ------------------------------------------------------------------ 工具

    private void now(LocalDateTime t) {
        when(clock.instant()).thenReturn(t.atZone(TAIPEI).toInstant());
    }

    private Reservation newReservation(LocalDateTime start) {
        return reservationRepository.save(Reservation.builder().member(member).vehicle(vehicle)
                .serviceItem(serviceItemRepository.findAll().get(0))
                .reservationDate(LocalDate.from(start)).timeSlotStart(LocalTime.from(start))
                .timeSlotEnd(LocalTime.from(start).plusHours(1)).totalAmount(new BigDecimal("500")).build());
    }

    private Payment paidByCard() {
        return payment(PaymentMethod.CREDIT_CARD, PaymentProviders.NEWEBPAY, PaymentStatus.PAID);
    }

    private Payment payment(PaymentMethod method, String provider, PaymentStatus status) {
        return paymentRepository.save(Payment.builder().reservation(reservation).amount(new BigDecimal("500"))
                .paymentMethod(method).provider(provider).paymentStatus(status)
                .merchantOrderNo(provider == null ? null
                        : "CWC" + UUID.randomUUID().toString().replace("-", "").substring(0, 16)).build());
    }

    /** 5 小時前（實際時間，排程不看 mock 時鐘）建立、金流回報沒付款的預約 */
    private void overdueUnpaid() {
        when(newebPayService.confirmUnpaid(anyLong())).thenReturn(true);
        Payment payment = payment(PaymentMethod.CREDIT_CARD, PaymentProviders.NEWEBPAY, PaymentStatus.UNPAID);
        LocalDateTime old = LocalDateTime.now().minusHours(5);
        db.update("update payments set created_at = ? where id = ?", old, payment.getId());
        db.update("update reservations set created_at = ? where id = ?", old, reservation.getId());
    }

    /** 略過 ShedLock 的 AOP（它會讓 20 秒內的第二次呼叫直接跳過） */
    private void runScheduler() {
        AopTestUtils.<UnpaidReservationScheduler>getTargetObject(scheduler).cancelUnpaidCreditCardReservations();
    }

    private ResultActions memberCancels() throws Exception {
        return cancelAs(UserPrincipal.fromMember(member));
    }

    private ResultActions cancelAs(UserPrincipal principal) throws Exception {
        return mvc.perform(put("/api/reservations/" + reservation.getId() + "/cancel")
                .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(principal)));
    }

    private ResultActions cancelAs(UserPrincipal principal, String body) throws Exception {
        return mvc.perform(put("/api/reservations/" + reservation.getId() + "/cancel")
                .header("Authorization", bearer(principal))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String bearer(UserPrincipal principal) {
        return "Bearer " + jwtTokenProvider.generateToken(principal);
    }

    private static String operatorBody(long employeeId) {
        return "{\"operatedByEmployeeId\":" + employeeId + "}";
    }

    private long newEmployee(String name, Long branchId, int status) {
        Employee employee = employeeRepository.save(Employee.builder().name(name).branchId(branchId).status(status).build());
        createdEmployeeIds.add(employee.getId());
        return employee.getId();
    }

    /** 用後台帳號查單筆預約，比對四個取消紀錄欄位（null 代表欄位存在但沒有資料） */
    private void assertRecord(Admin viewer, String... expected) throws Exception {
        ResultActions response = mvc.perform(get("/api/reservations/" + reservation.getId())
                .header("Authorization", bearer(UserPrincipal.fromAdmin(viewer)))).andExpect(status().isOk());
        for (int i = 0; i < RECORD_FIELDS.length; i++) {
            response.andExpect(jsonPath("$.data." + RECORD_FIELDS[i]).value(expected[i]));
        }
    }

    private void assertRejected(String reason, Payment payment) throws Exception {
        memberCancels().andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString(reason)))
                .andExpect(jsonPath("$.message", containsString("聯絡店家")));
        assertThat(reservationStatus()).isEqualTo(ReservationStatus.PENDING);
        assertThat(paymentStatus(payment)).isEqualTo(PaymentStatus.PAID);
        verify(newebPayService, never()).refundCreditCard(any());
        noMail();
    }

    /** 等信寄出，並確認之後沒有第二封；回傳信件內容 */
    private String onlyMail() {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(3000)).sendEmail(eq(EMAIL), contains("取消"), body.capture());
        verify(mailService, after(200).times(1)).sendEmail(anyString(), anyString(), anyString());
        return body.getValue();
    }

    private void noMail() {
        verify(mailService, after(200).never()).sendEmail(anyString(), anyString(), anyString());
    }

    private ReservationStatus reservationStatus() {
        return reservationRepository.findById(reservation.getId()).orElseThrow().getStatus();
    }

    private PaymentStatus paymentStatus(Payment payment) {
        return paymentRepository.findById(payment.getId()).orElseThrow().getPaymentStatus();
    }
}

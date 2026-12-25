package com.carwash.security;

import com.carwash.constant.AdminRole;
import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Member;
import com.carwash.entity.Reservation;
import com.carwash.entity.Vehicle;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.VehicleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.carwash.constant.ReservationStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 會員「我的預約」的排序：等付款的跨頁排在最前面，同組內離現在最近的在前。排序在資料庫做，所以要用真的資料庫驗證。
 */
@SpringBootTest
class MemberReservationOrderIntegrationTest extends AbstractAdminTotpIntegrationTest {

    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 9);

    @MockitoBean Clock clock;

    @Autowired MemberRepository memberRepository;
    @Autowired VehicleRepository vehicleRepository;
    @Autowired ServiceItemRepository serviceItemRepository;
    @Autowired ReservationRepository reservationRepository;
    @Autowired JwtTokenProvider jwtTokenProvider;
    @Autowired JdbcTemplate db;

    private Member member;
    private Vehicle vehicle;

    @BeforeEach
    void setUpMember() {
        when(clock.getZone()).thenReturn(TAIPEI);
        when(clock.instant()).thenReturn(LocalDateTime.of(2027, 3, 9, 12, 0).atZone(TAIPEI).toInstant());
        member = memberRepository.save(Member.builder()
                .username("it_order_" + UUID.randomUUID().toString().substring(0, 8))
                .password("x").phone("0912345678").realName("王小明").build());
        vehicle = vehicleRepository.save(Vehicle.builder().member(member).plateNumber("ORD-1234").build());
    }

    @AfterEach
    void cleanUp() {
        db.update("delete from reservations where member_id = ?", member.getId());
        db.update("delete from vehicles where id = ?", vehicle.getId());
        db.update("delete from members where id = ?", member.getId());
    }

    @Test
    void member_waitingPaymentFirst_acrossPages() throws Exception {
        // 建立順序刻意打亂；等付款的日期有比其他組遠、也有比其他組早的
        long cancelledPast = add(CANCELLED, -5, 10);
        long pendingFar = add(PENDING, 20, 10);
        long confirmedLater = add(CONFIRMED, 2, 9);
        long completedOld = add(COMPLETED, -10, 10);
        long pendingOverdueOld = add(PENDING, -3, 10);
        long pendingTomorrowLate = add(PENDING, 1, 14);
        long completedRecent = add(COMPLETED, -2, 10);
        long inProgress = add(IN_PROGRESS, 0, 11);
        long cancelledFuture = add(CANCELLED, 4, 10);
        long pendingTomorrowEarly = add(PENDING, 1, 10);
        long pendingOverdue = add(PENDING, -1, 10);
        long pendingToday = add(PENDING, 0, 16);

        List<Long> expected = List.of(
                pendingToday, pendingTomorrowEarly, pendingTomorrowLate, pendingFar, pendingOverdue, pendingOverdueOld,
                inProgress, confirmedLater,
                completedRecent, completedOld,
                cancelledFuture, cancelledPast);

        assertThat(allPages(memberToken(), 5, "")).isEqualTo(expected);
        assertThat(allPages(memberToken(), 100, "")).isEqualTo(expected);
    }

    @Test
    void member_filterKeepsOrderAndTotal() throws Exception {
        long confirmed = add(CONFIRMED, 1, 10);
        long pendingFar = add(PENDING, 9, 10);
        add(COMPLETED, -1, 10);
        long pendingNear = add(PENDING, 3, 10);

        JsonNode page = page(memberToken(), 0, 2, "&statuses=PENDING,CONFIRMED,IN_PROGRESS");

        assertThat(ids(page)).containsExactly(pendingNear, pendingFar);
        assertThat(page.path("totalElements").asInt()).isEqualTo(3);
        assertThat(ids(page(memberToken(), 1, 2, "&statuses=PENDING,CONFIRMED,IN_PROGRESS"))).containsExactly(confirmed);
    }

    /** 同一天同時段（兩台車）換頁時不可重複或漏掉 */
    @Test
    void member_sameTime_isStableAcrossPages() throws Exception {
        List<Long> created = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            created.add(add(PENDING, 1, 10));
        }

        assertThat(allPages(memberToken(), 1, "")).containsExactlyInAnyOrderElementsOf(created);
    }

    /** 後台查同一支 API 維持原本的「日期新的在前」 */
    @Test
    void staff_orderIsUnchanged() throws Exception {
        long pending = add(PENDING, 1, 10);
        long completed = add(COMPLETED, -2, 10);
        long confirmed = add(CONFIRMED, 3, 10);
        long cancelled = add(CANCELLED, 2, 10);
        String token = jwtTokenProvider.generateToken(UserPrincipal.fromAdmin(createAdmin(AdminRole.STAFF)));

        assertThat(allPages(token, 3, "")).containsExactly(confirmed, cancelled, pending, completed);
    }

    private long add(ReservationStatus status, int dayOffset, int hour) {
        return reservationRepository.save(Reservation.builder().member(member).vehicle(vehicle)
                .serviceItem(serviceItemRepository.findAll().get(0)).status(status)
                .reservationDate(TODAY.plusDays(dayOffset)).timeSlotStart(LocalTime.of(hour, 0))
                .timeSlotEnd(LocalTime.of(hour + 1, 0)).totalAmount(new BigDecimal("500")).build()).getId();
    }

    private String memberToken() {
        return jwtTokenProvider.generateToken(UserPrincipal.fromMember(member));
    }

    private JsonNode page(String token, int page, int size, String extra) throws Exception {
        return json(send(get("/api/reservations/member/" + member.getId() + "?page=" + page + "&size=" + size + extra),
                token, null)).path("data");
    }

    private List<Long> allPages(String token, int size, String extra) throws Exception {
        List<Long> all = new ArrayList<>();
        JsonNode first = page(token, 0, size, extra);
        all.addAll(ids(first));
        for (int i = 1; i < first.path("totalPages").asInt(); i++) {
            all.addAll(ids(page(token, i, size, extra)));
        }
        return all;
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.path("content").forEach(n -> ids.add(n.path("id").asLong()));
        return ids;
    }
}

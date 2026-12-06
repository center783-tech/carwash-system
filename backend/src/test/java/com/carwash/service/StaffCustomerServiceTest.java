package com.carwash.service;

import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Member;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.Vehicle;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.repository.MemberCouponRepository;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.VehicleRepository;
import com.carwash.repository.WalkInOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffCustomerServiceTest {

    @Mock private VehicleRepository vehicleRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private WalkInOrderRepository walkInOrderRepository;
    @Mock private ReservationRepository reservationRepository;
    @Mock private MemberCouponRepository memberCouponRepository;
    @InjectMocks private StaffCustomerService service;

    private final Member amy = Member.builder().id(7L).username("amy").realName("王小美")
            .phone("0912345678").lineUserId("U123").build();

    @Test
    void plateMatchIgnoresDashAndCase() {
        Vehicle v = Vehicle.builder().id(1L).plateNumber("abc1234").member(amy).build();
        when(vehicleRepository.findActiveByNormalizedPlate(1L, "ABC1234")).thenReturn(List.of(v));

        assertThat(service.findMember(1L, "ABC-1234", null)).contains(amy);
    }

    @Test
    void fallsBackToPhoneWhenPlateUnknown() {
        when(vehicleRepository.findActiveByNormalizedPlate(1L, "XYZ9999")).thenReturn(List.of());
        when(memberRepository.findFirstByBranchIdAndPhoneOrderByIdAsc(1L, "0912345678")).thenReturn(Optional.of(amy));

        assertThat(service.findMember(1L, "XYZ-9999", " 0912345678 ")).contains(amy);
    }

    @Test
    void lookupCountsWalkInVisitsForNonMember() {
        when(vehicleRepository.findActiveByNormalizedPlate(1L, "NEW1234")).thenReturn(List.of());
        WalkInOrder last = WalkInOrder.builder().id(3L).plateNumber("NEW-1234")
                .services(new ArrayList<>(List.of(ServiceItem.builder().id(1L).name("洗車").price(BigDecimal.TEN).build())))
                .originalAmount(BigDecimal.TEN).orderDate(LocalDate.now().minusDays(3)).orderTime(LocalTime.NOON).build();
        when(walkInOrderRepository.findHistoryByPlate(1L, "NEW-1234")).thenReturn(List.of(last, last));

        var res = service.lookup(1L, "new-1234", null);

        assertThat(res.memberId()).isNull();
        assertThat(res.visitCount()).isEqualTo(2);
        assertThat(res.lastServiceName()).isEqualTo("洗車");
        assertThat(res.lastVisitDate()).isEqualTo(LocalDate.now().minusDays(3));
    }

    @Test
    void lookupReturnsMemberInfo() {
        when(vehicleRepository.findActiveByNormalizedPlate(1L, "ABC1234")).thenReturn(List.of(
                Vehicle.builder().id(1L).plateNumber("ABC-1234").member(amy).build()));
        when(walkInOrderRepository.findHistoryByPlate(1L, "ABC-1234")).thenReturn(List.of());
        when(reservationRepository.findByMemberIdAndStatusOrderByReservationDateDesc(7L, ReservationStatus.COMPLETED))
                .thenReturn(List.of());
        when(memberCouponRepository.findByMemberIdAndIsUsed(7L, 0)).thenReturn(List.of());

        var res = service.lookup(1L, "ABC-1234", null);

        assertThat(res.memberId()).isEqualTo(7L);
        assertThat(res.memberName()).isEqualTo("王小美");
        assertThat(res.lineBound()).isTrue();
        assertThat(res.visitCount()).isZero();
    }

    @Test
    void lookupNeedsPlateOrPhone() {
        assertThatThrownBy(() -> service.lookup(1L, " ", null)).isInstanceOf(BusinessException.class);
    }
}

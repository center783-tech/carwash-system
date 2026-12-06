package com.carwash.service;

import com.carwash.constant.ReservationStatus;
import com.carwash.controller.dto.CustomerLookupResponse;
import com.carwash.entity.Member;
import com.carwash.entity.MemberCoupon;
import com.carwash.entity.Reservation;
import com.carwash.entity.Vehicle;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.repository.MemberCouponRepository;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.VehicleRepository;
import com.carwash.repository.WalkInOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 現場客人與會員的對應：現場不用註冊，但車牌或電話對得到會員時，
 * 把現場單掛到會員身上，平板也能看到來店紀錄與可用的優惠券。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffCustomerService {

    private final VehicleRepository vehicleRepository;
    private final MemberRepository memberRepository;
    private final WalkInOrderRepository walkInOrderRepository;
    private final ReservationRepository reservationRepository;
    private final MemberCouponRepository memberCouponRepository;

    /** 先用車牌找會員的車，找不到再用電話找會員 */
    public Optional<Member> findMember(Long branchId, String plate, String phone) {
        String normalized = normalizePlate(plate);
        if (normalized != null) {
            List<Vehicle> vehicles = vehicleRepository.findActiveByNormalizedPlate(branchId, normalized);
            if (!vehicles.isEmpty()) {
                return Optional.of(vehicles.get(0).getMember());
            }
        }
        String p = blankToNull(phone);
        if (p != null) {
            return memberRepository.findFirstByBranchIdAndPhoneOrderByIdAsc(branchId, p);
        }
        return Optional.empty();
    }

    public CustomerLookupResponse lookup(Long branchId, String plate, String phone) {
        if (blankToNull(plate) == null && blankToNull(phone) == null) {
            throw new BusinessException("請輸入車牌或電話");
        }
        Member member = findMember(branchId, plate, phone).orElse(null);

        List<WalkInOrder> walkIns = blankToNull(plate) == null
                ? List.of()
                : walkInOrderRepository.findHistoryByPlate(branchId, plate.trim().toUpperCase());
        List<Reservation> completed = member == null
                ? List.of()
                : reservationRepository.findByMemberIdAndStatusOrderByReservationDateDesc(
                        member.getId(), ReservationStatus.COMPLETED);

        LocalDate lastDate = null;
        String lastService = null;
        if (!walkIns.isEmpty()) {
            lastDate = walkIns.get(0).getOrderDate();
            lastService = walkIns.get(0).serviceNames();
        }
        if (!completed.isEmpty() && (lastDate == null || completed.get(0).getReservationDate().isAfter(lastDate))) {
            lastDate = completed.get(0).getReservationDate();
            lastService = completed.get(0).serviceNames();
        }

        int visits = walkIns.size() + completed.size();
        if (member == null) {
            return new CustomerLookupResponse(null, null, null, false, 0, visits, lastDate, lastService);
        }
        return new CustomerLookupResponse(
                member.getId(),
                CustomerLookupResponse.displayName(member),
                member.getPhone(),
                member.getLineUserId() != null,
                countUsableCoupons(member.getId()),
                visits,
                lastDate,
                lastService);
    }

    private int countUsableCoupons(Long memberId) {
        LocalDate today = LocalDate.now();
        return (int) memberCouponRepository.findByMemberIdAndIsUsed(memberId, 0).stream()
                .filter(mc -> mc.getRedeemStartedAt() == null)
                .map(MemberCoupon::getCoupon)
                .filter(c -> c != null && Integer.valueOf(1).equals(c.getStatus())
                        && (c.getEndDate() == null || !c.getEndDate().isBefore(today))
                        && (c.getStartDate() == null || !c.getStartDate().isAfter(today)))
                .count();
    }

    /** 車牌去掉連字號、空白並轉大寫，用來比對會員登記的車牌（會員可能沒打連字號） */
    static String normalizePlate(String plate) {
        if (plate == null) {
            return null;
        }
        String s = plate.replaceAll("[\\s-]", "").toUpperCase();
        return s.isEmpty() ? null : s;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

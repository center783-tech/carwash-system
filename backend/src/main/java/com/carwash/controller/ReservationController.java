package com.carwash.controller;

import com.carwash.constant.ReservationStatus;
import com.carwash.constant.SelfCancelPolicy;
import com.carwash.controller.dto.AssignEmployeeRequest;
import com.carwash.controller.dto.CancelReservationRequest;
import com.carwash.controller.dto.CreateReservationRequest;
import com.carwash.controller.dto.EmployeeResponse;
import com.carwash.controller.dto.MemberOrderPhotosResponse;
import com.carwash.controller.dto.ReservationResponse;
import com.carwash.entity.Reservation;
import com.carwash.exception.BusinessException;
import com.carwash.response.ApiResponse;
import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import com.carwash.service.OrderPhotoService;
import com.carwash.service.ReservationService;
import com.carwash.service.ReviewService;
import com.carwash.service.StoreCancelOperator;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Tag(name = "預約", description = "核心預約流程：選服務、選時段、選車輛、送出預約、確認/取消/完成")
@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final com.carwash.security.MemberAccess memberAccess;

    private final ReservationService reservationService;
    private final OrderPhotoService photoService;
    private final ReviewService reviewService;
    private final com.carwash.repository.ReservationRepository reservationRepository;

    @PostMapping
    public ApiResponse<ReservationResponse> create(@Valid @RequestBody CreateReservationRequest req,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        // 會員一律用登入者本人的 id，不信任 body 的 memberId；後台代客預約才採用 body 的值
        Long memberId = principal.getId();
        if (AccessGuard.isStaff(principal)) {
            memberId = req.getMemberId();
            if (memberId == null) {
                throw new BusinessException("請指定會員");
            }
        }
        Reservation reservation = reservationService.createReservation(
                memberId, req.getVehicleId(), req.resolveServiceIds(), req.getEmployeeId(), req.getZoneId(),
                req.getReservationDate(), req.getTimeSlotStart(), req.getCouponId(), req.getRemark());
        return ApiResponse.success("預約建立成功", ReservationResponse.from(reservation));
    }

    /** 會員自行取消的期限（開始前幾小時），給預約流程顯示說明；還沒有預約時才需要查這裡 */
    @GetMapping("/self-cancel-policy")
    public ApiResponse<Map<String, Integer>> selfCancelPolicy() {
        return ApiResponse.success(Map.of("hours", SelfCancelPolicy.HOURS));
    }

    @GetMapping("/{id}")
    public ApiResponse<ReservationResponse> getById(@PathVariable Long id,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        Reservation reservation = reservationService.getById(id);
        memberAccess.requireSelfOrStaff(reservation.getMember().getId(), principal);
        ReservationResponse response = respond(reservation, principal);
        response.setSelfCancelClosed(reservationService.isSelfCancelClosed(reservation));
        response.setReviewed(!reviewService.reviewedReservationIds(List.of(id)).isEmpty());
        return ApiResponse.success(response);
    }

    /** 取消紀錄（操作人帳號與姓名）只給後台看 */
    private static ReservationResponse respond(Reservation reservation, UserPrincipal principal) {
        return AccessGuard.isStaff(principal)
                ? ReservationResponse.forStaff(reservation) : ReservationResponse.from(reservation);
    }

    /** 後台只能操作自己分店的預約（總部不受限） */
    private void guardBranch(Long reservationId, UserPrincipal principal) {
        AccessGuard.requireBranch(principal, reservationService.getById(reservationId).getBranchId());
    }

    @PutMapping("/{id}/confirm")
    public ApiResponse<ReservationResponse> confirm(@PathVariable Long id,
                                                      @RequestParam(required = false) Long employeeId,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        guardBranch(id, principal);
        return ApiResponse.success("預約已確認", ReservationResponse.forStaff(reservationService.confirm(id, employeeId)));
    }

    @PutMapping("/{id}/assign")
    public ApiResponse<ReservationResponse> assignEmployee(@PathVariable Long id,
                                                             @RequestBody AssignEmployeeRequest req,
                                                             @AuthenticationPrincipal UserPrincipal principal) {
        guardBranch(id, principal);
        Reservation reservation = reservationService.assignEmployee(id, req.getEmployeeId());
        return ApiResponse.success(req.getEmployeeId() == null ? "已取消指派" : "指派員工成功",
                ReservationResponse.forStaff(reservation));
    }

    @GetMapping("/{id}/assignable-employees")
    public ApiResponse<List<EmployeeResponse>> assignableEmployees(@PathVariable Long id,
                                                                   @AuthenticationPrincipal UserPrincipal principal) {
        guardBranch(id, principal);
        return ApiResponse.success(reservationService.listAssignableEmployees(id).stream()
                .map(EmployeeResponse::from).collect(Collectors.toList()));
    }

    /**
     * 不帶內容的取消：會員、後台網頁、舊版平板。和下面的方法分開，
     * 因為網頁的 axios 送空內容時 Content-Type 是 x-www-form-urlencoded，合在一起會被 @RequestBody 拒絕。
     */
    @PutMapping("/{id}/cancel")
    public ApiResponse<ReservationResponse> cancel(@PathVariable Long id,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        return cancel(id, new CancelReservationRequest(null), principal);
    }

    /** 平板取消：帶操作人。操作人只在後台取消時採用，會員帶了也不理會 */
    @PutMapping(value = "/{id}/cancel", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<ReservationResponse> cancel(@PathVariable Long id,
                                                    @RequestBody CancelReservationRequest req,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(reservationService.getById(id).getMember().getId(), principal);
        // 會員自行取消有期限；後台不受限，但只能取消自己分店的預約
        Reservation cancelled;
        if (AccessGuard.isStaff(principal)) {
            guardBranch(id, principal);
            cancelled = reservationService.cancel(id,
                    new StoreCancelOperator(principal.getId(), principal.getUsername(), req.operatedByEmployeeId()));
        } else {
            cancelled = reservationService.cancelByMember(id);
        }
        return ApiResponse.success("預約已取消", respond(cancelled, principal));
    }

    @PutMapping("/{id}/complete")
    public ApiResponse<ReservationResponse> complete(@PathVariable Long id,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        guardBranch(id, principal);
        return ApiResponse.success("預約已完成", ReservationResponse.forStaff(reservationService.complete(id)));
    }

    @GetMapping("/member/{memberId}")
    public ApiResponse<Page<ReservationResponse>> listByMember(@PathVariable Long memberId,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "10") int size,
                                                                @RequestParam(required = false) List<ReservationStatus> statuses,
                                                                @AuthenticationPrincipal UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(memberId, principal);
        // 會員看自己的：等付款的排最前面；後台查同一支 API 維持日期新的在前
        Page<Reservation> found = AccessGuard.isStaff(principal)
                ? reservationService.listByMember(memberId, statuses, PageRequest.of(page, size,
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Order.desc("reservationDate"),
                                org.springframework.data.domain.Sort.Order.desc("timeSlotStart"),
                                org.springframework.data.domain.Sort.Order.desc("id"))))
                : reservationService.listForMember(memberId, statuses, PageRequest.of(page, size));
        Page<ReservationResponse> result = found
                .map(r -> {
                    ReservationResponse response = respond(r, principal);
                    response.setSelfCancelClosed(reservationService.isSelfCancelClosed(r));
                    return response;
                });
        List<Long> ids = result.getContent().stream().map(ReservationResponse::getId).toList();
        Map<Long, String> messages = photoService.messagesOfReservations(ids);
        Set<Long> withPhotos = photoService.reservationsWithPhotos(ids);
        Set<Long> reviewed = reviewService.reviewedReservationIds(ids);
        Map<Long, String> orderNos = orderNos(result.getContent());
        result.getContent().forEach(r -> {
            r.setOrderNo(orderNos.get(r.getId()));
            r.setStaffMessage(messages.get(r.getId()));
            r.setHasPhotos(withPhotos.contains(r.getId()));
            r.setReviewed(reviewed.contains(r.getId()));
        });
        return ApiResponse.success(result);
    }

    private static final String[] WEEK_LETTERS = {"A", "B", "C", "D", "E", "F", "G"}; // 週一=A … 週日=G

    /** 預約編號：星期字母＋當天（同分店）流水號，依建立順序、含已取消；算法和後台預約管理、營收明細一致 */
    private Map<Long, String> orderNos(List<ReservationResponse> list) {
        Map<Long, String> map = new java.util.HashMap<>();
        if (list.isEmpty()) {
            return map;
        }
        // 一位會員只屬於一間分店，所以整頁預約的分店相同
        Long branchId = list.get(0).getBranchId();
        Set<LocalDate> dates = list.stream().map(ReservationResponse::getReservationDate).collect(Collectors.toSet());
        Map<LocalDate, Integer> counters = new java.util.HashMap<>();
        for (Object[] row : reservationRepository.findIdAndDateByBranchAndDates(branchId, dates)) {
            LocalDate date = (LocalDate) row[1];
            int seq = counters.merge(date, 1, Integer::sum);
            map.put((Long) row[0], WEEK_LETTERS[date.getDayOfWeek().getValue() - 1] + String.format("%03d", seq));
        }
        return map;
    }

    /** 會員查看自己預約的洗車前照片與店家留言 */
    @GetMapping("/{id}/photos")
    public ApiResponse<MemberOrderPhotosResponse> photos(@PathVariable Long id,
                                                         @AuthenticationPrincipal UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(reservationService.getById(id).getMember().getId(), principal);
        return ApiResponse.success(photoService.memberView(id));
    }

    @GetMapping("/by-date-range")
    public ApiResponse<List<ReservationResponse>> listByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(reservationService
                .listByDateRange(AccessGuard.scopeBranch(principal, branchId), startDate, endDate).stream()
                .map(ReservationResponse::forStaff).collect(Collectors.toList()));
    }
}

package com.carwash.service.impl;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReportPeriod;
import com.carwash.constant.ReservationStatus;
import com.carwash.controller.dto.RevenueReportResponse;
import com.carwash.controller.dto.RevenueReportResponse.MethodItem;
import com.carwash.controller.dto.RevenueReportResponse.ReservationStats;
import com.carwash.controller.dto.RevenueReportResponse.ServiceItemRow;
import com.carwash.controller.dto.RevenueReportResponse.SourceItem;
import com.carwash.controller.dto.RevenueReportResponse.Summary;
import com.carwash.controller.dto.RevenueReportResponse.TrendPoint;
import com.carwash.entity.Payment;
import com.carwash.repository.PaymentRepository;
import com.carwash.entity.WalkInOrder;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.WalkInOrderRepository;
import com.carwash.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportServiceImpl implements ReportService {

    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("MM/dd");
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("yyyy-MM");

    private final PaymentRepository paymentRepository;
    private final ReservationRepository reservationRepository;
    private final WalkInOrderRepository walkInOrderRepository;

    @Override
    public RevenueReportResponse revenueReport(ReportPeriod period, LocalDate date) {
        LocalDate start = startOf(period, date);
        LocalDate endExclusive = plus(period, start, 1);
        LocalDate endInclusive = endExclusive.minusDays(1);
        LocalDate prevStart = plus(period, start, -1);

        List<Payment> settled = paymentRepository.findSettledBetween(
                List.of(PaymentStatus.PAID, PaymentStatus.REFUNDED), start, endExclusive);
        List<Payment> paid = settled.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.PAID).toList();
        List<Payment> refunded = settled.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.REFUNDED).toList();

        // 營收 = 預約的已付款付款單 + 現場訂單（現場操作台，一律現金）
        List<Entry> entries = entries(paid, walkInOrderRepository.findPaidBetween(start, endExclusive));
        BigDecimal revenue = sumEntries(entries);
        BigDecimal previousRevenue = sumEntries(entries(
                paymentRepository.findSettledBetween(List.of(PaymentStatus.PAID), prevStart, start),
                walkInOrderRepository.findPaidBetween(prevStart, start)));

        Summary summary = new Summary(
                revenue,
                entries.size(),
                entries.isEmpty() ? BigDecimal.ZERO : revenue.divide(BigDecimal.valueOf(entries.size()), 0, RoundingMode.HALF_UP),
                sum(refunded),
                refunded.size(),
                previousRevenue,
                growthRate(revenue, previousRevenue));

        ReservationStats reservations = new ReservationStats(
                reservationRepository.countByReservationDateBetween(start, endInclusive),
                reservationRepository.countByReservationDateBetweenAndStatus(start, endInclusive, ReservationStatus.COMPLETED),
                reservationRepository.countByReservationDateBetweenAndStatus(start, endInclusive, ReservationStatus.CANCELLED));

        return new RevenueReportResponse(period, start, endInclusive, summary, reservations,
                trend(period, start, endInclusive, entries), byMethod(entries), byService(entries),
                bySource(entries));
    }

    /** 營收明細的共同格式，讓預約付款與現場訂單可以一起彙總 */
    private record Entry(Source source, LocalDateTime serviceAt, BigDecimal amount, PaymentMethod method,
                         Map<String, BigDecimal> serviceShares) {
    }

    /** 一筆訂單含多個服務時，依各項目原價比例分攤實收金額，最後一項吸收尾差 */
    private static Map<String, BigDecimal> shareByService(List<com.carwash.entity.ServiceItem> items, BigDecimal paid) {
        Map<String, BigDecimal> shares = new LinkedHashMap<>();
        BigDecimal total = items.stream().map(com.carwash.entity.ServiceItem::getPrice)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            BigDecimal share;
            if (items.size() == 1 || i == items.size() - 1) {
                share = paid.subtract(allocated);
            } else if (total.signum() == 0) {
                share = BigDecimal.ZERO;
            } else {
                share = paid.multiply(items.get(i).getPrice()).divide(total, 2, java.math.RoundingMode.HALF_UP);
            }
            allocated = allocated.add(share);
            shares.merge(items.get(i).getName(), share, BigDecimal::add);
        }
        return shares;
    }

    private enum Source { RESERVATION, WALK_IN }

    private static List<Entry> entries(List<Payment> paid, List<WalkInOrder> walkIns) {
        List<Entry> list = new ArrayList<>();
        for (Payment p : paid) {
            list.add(new Entry(Source.RESERVATION, serviceTimeOf(p), p.getAmount(), p.getPaymentMethod(),
                    shareByService(p.getReservation().allServices(), p.getAmount())));
        }
        for (WalkInOrder o : walkIns) {
            list.add(new Entry(Source.WALK_IN, o.getOrderDate().atTime(o.getOrderTime()), o.getPaidAmount(),
                    o.getPaymentMethod(), shareByService(o.getServices(), o.getPaidAmount())));
        }
        return list;
    }

    private static BigDecimal sumEntries(List<Entry> entries) {
        return entries.stream().map(Entry::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ---------------------------------------------------------------- 區間計算

    static LocalDate startOf(ReportPeriod period, LocalDate date) {
        return switch (period) {
            case DAY -> date;
            case WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> date.withDayOfMonth(1);
            case QUARTER -> LocalDate.of(date.getYear(), ((date.getMonthValue() - 1) / 3) * 3 + 1, 1);
        };
    }

    /** 從區間起點往後（或往前）移動 n 個區間 */
    static LocalDate plus(ReportPeriod period, LocalDate start, int n) {
        return switch (period) {
            case DAY -> start.plusDays(n);
            case WEEK -> start.plusWeeks(n);
            case MONTH -> start.plusMonths(n);
            case QUARTER -> start.plusMonths(3L * n);
        };
    }

    // ---------------------------------------------------------------- 彙總

    private static BigDecimal sum(List<Payment> payments) {
        return payments.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal growthRate(BigDecimal current, BigDecimal previous) {
        if (previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous).multiply(BigDecimal.valueOf(100))
                .divide(previous, 1, RoundingMode.HALF_UP);
    }

    /** 當日按小時；週、月按天；季按月。沒有營收的時段也要有一筆 0，圖表才不會斷掉 */
    private static List<TrendPoint> trend(ReportPeriod period, LocalDate start, LocalDate endInclusive, List<Entry> paid) {
        Map<String, BigDecimal> revenue = new LinkedHashMap<>();
        Function<LocalDateTime, String> bucket;

        if (period == ReportPeriod.DAY) {
            for (int h = 0; h < 24; h++) {
                revenue.put(String.format("%02d:00", h), BigDecimal.ZERO);
            }
            bucket = t -> String.format("%02d:00", t.getHour());
        } else if (period == ReportPeriod.QUARTER) {
            for (LocalDate m = start; !m.isAfter(endInclusive); m = m.plusMonths(1)) {
                revenue.put(m.format(MONTH_LABEL), BigDecimal.ZERO);
            }
            bucket = t -> t.format(MONTH_LABEL);
        } else {
            for (LocalDate d = start; !d.isAfter(endInclusive); d = d.plusDays(1)) {
                revenue.put(d.format(DAY_LABEL), BigDecimal.ZERO);
            }
            bucket = t -> t.format(DAY_LABEL);
        }

        Map<String, Long> count = new LinkedHashMap<>();
        revenue.keySet().forEach(k -> count.put(k, 0L));
        for (Entry p : paid) {
            String key = bucket.apply(p.serviceAt());
            revenue.merge(key, p.amount(), BigDecimal::add);
            count.merge(key, 1L, Long::sum);
        }
        return revenue.entrySet().stream()
                .map(e -> new TrendPoint(e.getKey(), e.getValue(), count.get(e.getKey())))
                .toList();
    }

    /** 營收認列時間 = 預約的服務日期與開始時間（不是付款時間） */
    private static LocalDateTime serviceTimeOf(Payment p) {
        return p.getReservation().getReservationDate().atTime(p.getReservation().getTimeSlotStart());
    }

    private static List<MethodItem> byMethod(List<Entry> paid) {
        Map<PaymentMethod, BigDecimal> revenue = new EnumMap<>(PaymentMethod.class);
        Map<PaymentMethod, Long> count = new EnumMap<>(PaymentMethod.class);
        for (Entry p : paid) {
            revenue.merge(p.method(), p.amount(), BigDecimal::add);
            count.merge(p.method(), 1L, Long::sum);
        }
        return revenue.entrySet().stream()
                .map(e -> new MethodItem(e.getKey(), e.getValue(), count.get(e.getKey())))
                .sorted(Comparator.comparing(MethodItem::revenue).reversed())
                .toList();
    }

    private static List<ServiceItemRow> byService(List<Entry> paid) {
        Map<String, BigDecimal> revenue = new LinkedHashMap<>();
        Map<String, Long> count = new LinkedHashMap<>();
        for (Entry p : paid) {
            p.serviceShares().forEach((name, share) -> {
                revenue.merge(name, share, BigDecimal::add);
                count.merge(name, 1L, Long::sum);
            });
        }
        return revenue.entrySet().stream()
                .map(e -> new ServiceItemRow(e.getKey(), e.getValue(), count.get(e.getKey())))
                .sorted(Comparator.comparing(ServiceItemRow::revenue).reversed())
                .toList();
    }

    /** 預約與現場兩個來源固定都回傳（即使為 0），前端並列顯示 */
    private static List<SourceItem> bySource(List<Entry> paid) {
        return java.util.Arrays.stream(Source.values())
                .map(s -> {
                    List<Entry> mine = paid.stream().filter(e -> e.source() == s).toList();
                    return new SourceItem(s.name(), sumEntries(mine), mine.size());
                })
                .toList();
    }
}

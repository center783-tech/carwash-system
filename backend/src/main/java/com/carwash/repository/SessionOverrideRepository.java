package com.carwash.repository;

import com.carwash.constant.ShiftPeriod;
import com.carwash.entity.SessionOverride;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface SessionOverrideRepository extends JpaRepository<SessionOverride, Long> {

    List<SessionOverride> findByOverrideDate(LocalDate overrideDate);

    Optional<SessionOverride> findByOverrideDateAndPeriod(LocalDate overrideDate, ShiftPeriod period);

    List<SessionOverride> findByOverrideDateGreaterThanEqualOrderByOverrideDateAscPeriodAsc(LocalDate from);

    /** 某天各班別的設定（沒出現的班別用預設）。給 BusinessHours 判斷時段用 */
    default Map<ShiftPeriod, Boolean> overridesFor(LocalDate date) {
        Map<ShiftPeriod, Boolean> map = new EnumMap<>(ShiftPeriod.class);
        findByOverrideDate(date).forEach(o -> map.put(o.getPeriod(), o.getOpen()));
        return map;
    }
}

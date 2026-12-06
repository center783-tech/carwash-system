package com.carwash.repository;

import com.carwash.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    List<Vehicle> findByMemberId(Long memberId);

    List<Vehicle> findByMemberIdAndDeleted(Long memberId, Integer deleted);

    Optional<Vehicle> findByPlateNumber(String plateNumber);

    /** 建立預約時先鎖住這台車，避免同一台車同時送出兩筆預約都通過重疊檢查 */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    /** 現場用車牌找會員的車：忽略大小寫與連字號，只找未刪除的 */
    @org.springframework.data.jpa.repository.Query("select v from Vehicle v join fetch v.member "
            + "where v.deleted = 0 and v.member.branchId = :branchId "
            + "and upper(replace(v.plateNumber, '-', '')) = :plate order by v.id")
    List<Vehicle> findActiveByNormalizedPlate(@org.springframework.data.repository.query.Param("branchId") Long branchId,
                                              @org.springframework.data.repository.query.Param("plate") String plate);
}

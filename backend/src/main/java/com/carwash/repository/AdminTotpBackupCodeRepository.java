package com.carwash.repository;

import com.carwash.entity.AdminTotpBackupCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdminTotpBackupCodeRepository extends JpaRepository<AdminTotpBackupCode, Long> {

    List<AdminTotpBackupCode> findByAdminIdAndUsedAtIsNull(Long adminId);

    void deleteByAdminId(Long adminId);
}

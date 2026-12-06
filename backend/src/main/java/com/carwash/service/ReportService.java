package com.carwash.service;

import com.carwash.constant.ReportPeriod;
import com.carwash.controller.dto.RevenueReportResponse;

import java.time.LocalDate;

public interface ReportService {

    /** 產生 date 所在的當日／週／月／季的營收報表 */
    /** branchId 為 null 代表合併全部分店（只有總部會傳 null），否則只算該分店 */
    RevenueReportResponse revenueReport(Long branchId, ReportPeriod period, LocalDate date);
}

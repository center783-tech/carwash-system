package com.carwash.controller.dto;

/**
 * 取消預約的選填內容。
 *
 * @param operatedByEmployeeId 平板選的操作人；網頁與舊版平板不會帶
 */
public record CancelReservationRequest(Long operatedByEmployeeId) {
}

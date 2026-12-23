package com.carwash.service;

/**
 * 店家取消預約的操作人，用來留紀錄。
 *
 * @param adminId     登入的後台帳號 id（一律取自登入身分，不採用前端傳入的值）
 * @param accountName 登入的後台帳號
 * @param employeeId  平板選的操作人，可為 null（網頁取消、舊版平板）
 */
public record StoreCancelOperator(Long adminId, String accountName, Long employeeId) {
}

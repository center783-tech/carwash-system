import request from './request'

export function adminLogin(data) {
  // data: { username, password } -> { token, userId, username, role }
  return request.post('/admin/login', data)
}

// 後台帳號修改自己的密碼：data { currentPassword, newPassword, code }，已啟用兩步驟驗證的帳號 code 必填
export function changeAdminPassword(data) {
  return request.post('/admin/password', data)
}

// 現場訂單列表（唯讀）；日期 'YYYY-MM-DD'，不帶就是今天
export function listWalkInOrders(startDate, endDate) {
  return request.get('/admin/walk-in-orders', { params: { startDate, endDate } })
}

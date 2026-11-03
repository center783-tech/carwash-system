import request from './request'

export function adminLogin(data) {
  // data: { username, password } -> { token, userId, username, role }
  return request.post('/admin/login', data)
}

// 現場訂單列表（唯讀）；日期 'YYYY-MM-DD'，不帶就是今天
export function listWalkInOrders(startDate, endDate) {
  return request.get('/admin/walk-in-orders', { params: { startDate, endDate } })
}

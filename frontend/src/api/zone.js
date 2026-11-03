import request from './request'

// 會員預約：指定日期時段下各車位區的剩餘車位 -> [{ id, name, capacity, available }]
export function getZoneAvailability(date, start, serviceIds) {
  return request.get('/zones/availability', { params: { date, start, serviceIds: [].concat(serviceIds).join(',') } })
}

// 會員預約：指定日期下各時段的剩餘車位（所有車位區加總） -> [{ time: 'HH:mm', available }]
export function getSlotAvailability(date, serviceIds) {
  return request.get('/zones/slots', { params: { date, serviceIds: [].concat(serviceIds).join(',') } })
}

// 後台用
export function listZones() {
  return request.get('/admin/zones')
}

export function createZone(data) {
  // data: { name, capacity, status }
  return request.post('/admin/zones', data)
}

export function updateZone(id, data) {
  return request.put(`/admin/zones/${id}`, data)
}

// 休息日：會員預約用（今天起的休息日清單） -> [{ id, closedDate, reason }]
export function listClosedDates() {
  return request.get('/closed-dates')
}

export function createClosedDate(data) {
  // data: { closedDate: 'YYYY-MM-DD', reason }
  return request.post('/admin/closed-dates', data)
}

export function createClosedDates(dates) {
  // dates: ['YYYY-MM-DD', ...]，一次設定多天，備註之後再逐筆補
  return request.post('/admin/closed-dates/batch', { dates })
}

export function updateClosedDateReason(id, reason) {
  return request.put(`/admin/closed-dates/${id}`, { reason })
}

export function deleteClosedDate(id) {
  return request.delete(`/admin/closed-dates/${id}`)
}


// 班別設定：會員預約用（今天起和預設不同的班別） -> [{ id, overrideDate, period: 'MORNING' | 'AFTERNOON' | 'EVENING', open }]
// 預設：上午班、下午班營業，晚班不營業；這裡只會出現「和預設不同」的日子
export function listSessionOverrides() {
  return request.get('/session-overrides')
}

export function saveSessionOverrides(dates, period, open) {
  // 一次設定多天的同一個班別；open=true 營業（加開晚班）、false 休息
  return request.post('/admin/session-overrides/batch', { dates, period, open })
}

export function deleteSessionOverride(id) {
  return request.delete(`/admin/session-overrides/${id}`)
}

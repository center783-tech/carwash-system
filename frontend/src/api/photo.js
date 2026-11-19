import request from './request'

// 洗車前照片（車內／車外）；type：'reservations'（線上預約）或 'walk-in-orders'（現場單）

export function listOrderPhotos(type, orderId) {
  return request.get(`/staff/photos/${type}/${orderId}`)
}

/** category：'EXTERIOR' 車外、'INTERIOR' 車內；file 為 File 或 Blob */
export function uploadOrderPhoto(type, orderId, category, file, filename) {
  const form = new FormData()
  form.append('category', category)
  form.append('file', file, filename || file.name)
  // 手機網路上傳照片比較慢，放寬逾時
  return request.post(`/staff/photos/${type}/${orderId}`, form, { timeout: 60000 })
}

export function deleteOrderPhoto(photoId) {
  return request.delete(`/staff/photos/${photoId}`)
}

/** 給會員的留言：{ message, updatedAt }，沒有留言時 message 為 null */
export function getOrderMessage(type, orderId) {
  return request.get(`/staff/photos/${type}/${orderId}/message`)
}

/** 空白代表刪除留言；內容有變更時後端會寄 Email 通知會員 */
export function saveOrderMessage(type, orderId, message) {
  return request.put(`/staff/photos/${type}/${orderId}/message`, { message })
}

/** 會員查看自己預約的照片與店家留言：{ message: { message, updatedAt }, photos } */
export function getMyReservationPhotos(reservationId) {
  return request.get(`/reservations/${reservationId}/photos`)
}

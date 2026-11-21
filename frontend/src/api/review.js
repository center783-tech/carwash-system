import request from './request'

export function createReview(data) {
  // data: { reservationId, memberId, rating, comment }；每筆訂單只能評價一次
  return request.post('/reviews', data)
}

export function listReviewsByMember(memberId, page = 0, size = 10) {
  return request.get(`/reviews/member/${memberId}`, { params: { page, size } })
}

// 公開評價（不用登入，會員帳號半隱藏）
export function listPublicReviews(page = 0, size = 10) {
  return request.get('/reviews/public', { params: { page, size } })
}

// 公開評價的平均分數與各星等數量
export function getPublicReviewSummary() {
  return request.get('/reviews/public/summary')
}

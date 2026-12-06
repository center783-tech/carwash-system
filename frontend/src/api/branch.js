import request from './request'

// 營業中的分店（公開，會員註冊、登入、預約前選分店用）
export function listBranches() {
  return request.get('/branches')
}

// 以下僅限總部 ADMIN
export function listAllBranches() {
  return request.get('/admin/branches')
}

export function createBranch(data) {
  // data: { code, name, address, phone, status, sortOrder }
  return request.post('/admin/branches', data)
}

export function updateBranch(id, data) {
  return request.put(`/admin/branches/${id}`, data)
}

// 新分店複製另一間分店的服務項目與組合內容（目標分店必須還沒有服務項目）
export function copyServices(sourceBranchId, targetBranchId) {
  return request.post('/services/copy-from-branch', null, { params: { sourceBranchId, targetBranchId } })
}

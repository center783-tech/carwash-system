import request from './request'

// 後台兩步驟驗證（TOTP，Google Authenticator）

// 登入第二步：data { challengeToken, code }，code 可以是 6 位數驗證碼或備用碼；回傳格式同 adminLogin
export function totpVerify(data) {
  return request.post('/admin/totp/verify', data)
}

// { enabled, required, backupCodesRemaining }
export function getTotpStatus() {
  return request.get('/admin/totp/status')
}

// { otpauthUri, qrCodeBase64, secret }
export function totpSetup() {
  return request.post('/admin/totp/setup')
}

// 回傳 { backupCodes: [...] }，備用碼只會顯示這一次
export function totpEnable(code) {
  return request.post('/admin/totp/enable', { code })
}

export function totpDisable(password, code) {
  return request.post('/admin/totp/disable', { password, code })
}

export function totpRegenerateBackupCodes(password, code) {
  return request.post('/admin/totp/backup-codes/regenerate', { password, code })
}

// 總部重置其他帳號的兩步驟驗證（手機遺失）
export function resetAccountTotp(accountId) {
  return request.post(`/admin/accounts/${accountId}/totp/reset`)
}

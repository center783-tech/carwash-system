export const PASSWORD_CONFIRMATION_REQUIRED = '請確認新密碼'
export const PASSWORD_CONFIRMATION_MISMATCH = '兩次輸入的新密碼不一致'

export function getPasswordConfirmationError(password, confirmation) {
  if (!confirmation) return PASSWORD_CONFIRMATION_REQUIRED
  if (password !== confirmation) return PASSWORD_CONFIRMATION_MISMATCH
  return ''
}

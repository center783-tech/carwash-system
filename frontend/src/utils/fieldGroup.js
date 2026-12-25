// 一張表單裡的欄位群組，以及各表單共用的檢查。
// 檢查函式回傳錯誤文字，沒問題回傳空字串；規則沿用網站與後端現有的，不另外發明
import { isValidPassword, PASSWORD_MESSAGE } from './password'
import { isValidPhone, PHONE_MESSAGE } from './phone'

export function createFieldGroup() {
  const fields = []
  return {
    /** 欄位掛上時登記，回傳取消登記 */
    add(field) {
      fields.push(field)
      return () => {
        const i = fields.indexOf(field)
        if (i >= 0) fields.splice(i, 1)
      }
    },
    /** 每一欄都檢查（錯的都要顯示），焦點移到第一個錯的；全部通過回傳 true */
    validate() {
      const invalid = fields.filter((field) => !field.validate())
      invalid[0]?.focus()
      return !invalid.length
    },
    reset() {
      fields.forEach((field) => field.reset())
    }
  }
}

export const required = (message) => (v) => (String(v ?? '').trim() ? '' : message)

export const usernameRule = (v) => {
  if (!String(v ?? '').trim()) return '請輸入帳號'
  return v.length >= 4 && v.length <= 50 ? '' : '帳號長度須介於 4~50 字元'
}
export const passwordRule = (v) => (isValidPassword(v) ? '' : PASSWORD_MESSAGE)
// 後端用 @Email，只要求「前面@後面」、中間沒有空白
export const emailRule = (v) => {
  const text = String(v ?? '').trim()
  if (!text) return '請輸入 Email'
  return /^[^\s@]+@[^\s@]+$/.test(text) ? '' : 'Email 格式不正確'
}
export const phoneRule = (v) => (isValidPhone(v) ? '' : PHONE_MESSAGE)
export const optionalPhoneRule = (v) => (v ? phoneRule(v) : '')
export const codeRule = (v) => {
  if (!v) return '請輸入 Email 驗證碼'
  return /^\d{6}$/.test(v) ? '' : '驗證碼為 6 位數字'
}

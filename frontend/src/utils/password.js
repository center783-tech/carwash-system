// 密碼規則（會員與後台共用），要和後端 RegexConstants.PASSWORD_REGEX 一致
export const PASSWORD_REGEX = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)[A-Za-z\d@$!%*#?&]{8,}$/

export const PASSWORD_MESSAGE = '密碼至少 8 碼，需同時包含大寫字母、小寫字母與數字'

export const PASSWORD_PLACEHOLDER = '至少 8 碼，含大小寫英文與數字'

// 逐條列出，給 PasswordRules 元件邊打邊打勾
export const PASSWORD_RULES = [
  { text: '至少 8 碼', test: (v) => v.length >= 8 },
  { text: '包含大寫英文字母（A~Z）', test: (v) => /[A-Z]/.test(v) },
  { text: '包含小寫英文字母（a~z）', test: (v) => /[a-z]/.test(v) },
  { text: '包含數字（0~9）', test: (v) => /\d/.test(v) },
  { text: '只能用英文、數字與符號 @$!%*#?&（不能有空白或中文）', test: (v) => /^[A-Za-z\d@$!%*#?&]+$/.test(v) }
]

export const isValidPassword = (v) => PASSWORD_REGEX.test(v || '')

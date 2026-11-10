import { ElNotification } from 'element-plus'
import router from '@/router'
import { getMember } from '@/api/member'

// 手機：09 開頭共 10 碼；空白、橫線、括號先去掉（後端 MemberServiceImpl.normalizePhone 也是同樣規則）
export const normalizePhone = (v) => (v || '').replace(/[\s\-()]/g, '')
export const isValidPhone = (v) => /^09\d{8}$/.test(normalizePhone(v))
export const PHONE_MESSAGE = '手機格式不正確，請輸入 09 開頭的 10 碼數字'

/**
 * LINE／Google 登入建立的會員沒有手機：登入後提醒一次，點了到個人資料補填。
 * 只是提醒，查不到資料就安靜略過；真正擋住的是預約頁送出前。
 */
export async function remindMissingPhone(userId) {
  try {
    const member = await getMember(userId)
    if (member?.phone) return
    const n = ElNotification({
      title: '請補填聯絡手機',
      message: '預約前需要填寫手機，店家才能在需要時聯絡您。點這裡前往個人資料填寫。',
      type: 'warning',
      duration: 10000,
      onClick: () => {
        n.close()
        router.push('/profile')
      }
    })
  } catch {
    // 提醒失敗不影響登入
  }
}

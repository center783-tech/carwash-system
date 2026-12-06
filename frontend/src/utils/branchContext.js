// 目前選的分店。後台只有總部（ADMIN）會選，店長與店員由後端固定成自己的分店；
// 會員端是註冊／登入時選的分店，沒登入的訪客用它瀏覽服務項目。
// 只存 localStorage（讀寫都包 try/catch）：api/request.js 要同步讀，不能依賴 Pinia。
const ADMIN_KEY = 'admin_selectedBranch'
const MEMBER_KEY = 'member_selectedBranch'

function read(key) {
  try {
    const v = localStorage.getItem(key)
    return v ? Number(v) : null
  } catch {
    return null
  }
}

function write(key, id) {
  try {
    if (id == null) localStorage.removeItem(key)
    else localStorage.setItem(key, String(id))
  } catch {
    // 無法儲存時略過
  }
}

/** 總部在後台選的分店；null = 全部分店 */
export const getAdminBranchId = () => read(ADMIN_KEY)
export const setAdminBranchId = (id) => write(ADMIN_KEY, id)

/** 會員端選的分店；null = 還沒選（視為總店） */
export const getMemberBranchId = () => read(MEMBER_KEY)
export const setMemberBranchId = (id) => write(MEMBER_KEY, id)

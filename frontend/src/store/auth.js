import { defineStore } from 'pinia'
import { setMemberBranchId } from '@/utils/branchContext'

// 會員與後台的登入分開存放：同一個瀏覽器可以同時登入兩邊，互不影響、各自登出。
// API 要帶哪一組 token 由目前頁面決定（/admin 開頭用後台），見 api/request.js。
const FIELDS = ['token', 'userId', 'username', 'role', 'branchId']
const BACKOFFICE_ROLES = ['ADMIN', 'MANAGER', 'STAFF', 'EMPLOYEE']

function read(key) {
  try {
    return localStorage.getItem(key)
  } catch {
    return null
  }
}

function write(key, value) {
  try {
    if (value == null || value === '') localStorage.removeItem(key)
    else localStorage.setItem(key, value)
  } catch {
    // 瀏覽器禁用儲存時略過，只在這次開啟期間有效
  }
}

// 舊版只有一組 token / userId / username / role：依角色搬到會員或後台，之後不用重新登入
function migrateLegacy() {
  const token = read('token')
  if (!token) return
  const prefix = BACKOFFICE_ROLES.includes(read('role')) ? 'admin_' : 'member_'
  if (!read(prefix + 'token')) {
    for (const f of FIELDS) write(prefix + f, read(f))
  }
  for (const f of FIELDS) write(f, null)
}
migrateLegacy()

function createAuthStore(id, prefix) {
  return defineStore(id, {
    state: () => ({
      token: read(prefix + 'token') || '',
      userId: read(prefix + 'userId') || null,
      username: read(prefix + 'username') || '',
      role: read(prefix + 'role') || '', // MEMBER / ADMIN / MANAGER / STAFF / EMPLOYEE
      // 所屬分店；總部 ADMIN 沒有（null），可看全部分店
      branchId: read(prefix + 'branchId') ? Number(read(prefix + 'branchId')) : null
    }),

    getters: {
      isLoggedIn: (state) => !!state.token,
      // 後台完整功能：ADMIN / MANAGER / STAFF
      isAdmin: (state) => ['ADMIN', 'MANAGER', 'STAFF'].includes(state.role),
      // 總部：可切換、查看全部分店
      isHeadquarters: (state) => state.role === 'ADMIN',
      // 能看營收報表、管理帳號：總部與店長
      canManage: (state) => state.role === 'ADMIN' || state.role === 'MANAGER',
      // 能進後台（含只能看班表的 EMPLOYEE）
      isBackoffice: (state) => BACKOFFICE_ROLES.includes(state.role)
    },

    actions: {
      // 對應後端 LoginResponse { token, userId, username, role, branchId }
      setAuth({ token, userId, username, role, branchId }) {
        this.token = token
        this.userId = userId
        this.username = username
        this.role = role
        this.branchId = branchId ?? null
        for (const f of FIELDS) write(prefix + f, this[f])
        // 會員帳號屬於某間分店：之後瀏覽服務項目、預約都以這間為準
        if (prefix === 'member_' && branchId) setMemberBranchId(branchId)
      },

      logout() {
        this.token = ''
        this.userId = null
        this.username = ''
        this.role = ''
        this.branchId = null
        // 只清這一邊的登入資訊；不能用 localStorage.clear()，否則另一邊的登入與「記住帳號」也會被刪掉
        for (const f of FIELDS) write(prefix + f, null)
      }
    }
  })
}

/** 會員端登入（/login、LINE、Google）。 */
export const useAuthStore = createAuthStore('auth', 'member_')

/** 後台登入（/admin/login）。 */
export const useAdminAuthStore = createAuthStore('adminAuth', 'admin_')

/** 後台頁面（/admin 開頭）用後台登入，其他頁面用會員登入。 */
export function isAdminPath(path) {
  return path === '/admin' || path.startsWith('/admin/')
}

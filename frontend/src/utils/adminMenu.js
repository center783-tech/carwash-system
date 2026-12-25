// 後台選單的分類、權限與開合記憶。權限條件沿用原本選單與路由守衛的判斷（isAdmin / canManage / isHeadquarters），
// 只決定畫面顯示什麼，真正的權限仍由路由守衛與後端檢查。

const admin = (auth) => auth.isAdmin
const manager = (auth) => auth.isAdmin && auth.canManage
const headquarters = (auth) => auth.isAdmin && auth.isHeadquarters
const scheduleOnly = (auth) => !auth.isAdmin

const GROUPS = [
  {
    id: 'daily',
    label: '每日營運',
    items: [
      { to: '/admin/dashboard', label: '總覽', icon: 'DataBoard', show: admin },
      { to: '/admin/reservations', label: '預約管理', icon: 'Calendar', show: admin },
      { to: '/admin/walk-in-orders', label: '現場訂單', icon: 'Tickets', show: admin },
      { to: '/admin/schedule', label: '總班表', icon: 'Timer', show: scheduleOnly }
    ]
  },
  {
    id: 'store',
    label: '門市設定',
    items: [
      { to: '/admin/services', label: '服務項目', icon: 'SetUp', show: admin },
      { to: '/admin/zones', label: '車位管理', icon: 'Van', show: admin },
      { to: '/admin/closed-dates', label: '休息日', icon: 'CircleClose', show: admin },
      { to: '/admin/branches', label: '分店管理', icon: 'OfficeBuilding', show: headquarters }
    ]
  },
  {
    id: 'people',
    label: '人員與帳號',
    items: [
      { to: '/admin/employees', label: '員工管理', icon: 'User', show: admin },
      { to: '/admin/accounts', label: '帳號管理', icon: 'UserFilled', show: manager },
      { to: '/admin/security', label: '帳號安全', icon: 'Lock', show: admin }
    ]
  },
  {
    id: 'growth',
    label: '行銷與報表',
    items: [
      { to: '/admin/coupons', label: '優惠券', icon: 'Discount', show: admin },
      { to: '/admin/reports', label: '營收報表', icon: 'TrendCharts', show: manager }
    ]
  }
]

/** 這個登入身分看得到的分類與項目；整個分類都沒有權限就不顯示 */
export function visibleMenu(auth) {
  return GROUPS
    .map((g) => ({ ...g, items: g.items.filter((i) => i.show(auth)) }))
    .filter((g) => g.items.length > 0)
}

export const isCurrentGroup = (group, path) => group.items.some((i) => i.to === path)

export const MENU_STATE_KEY = 'admin_menu_state'

/** { mini: 整條選單只剩圖示, closed: 收起的分類 id }。讀不到或內容壞掉就用預設（全部展開） */
export function readMenuState(storage = () => window.localStorage) {
  try {
    const saved = JSON.parse(storage().getItem(MENU_STATE_KEY))
    return {
      mini: saved?.mini === true,
      closed: Array.isArray(saved?.closed) ? saved.closed.filter((id) => typeof id === 'string') : []
    }
  } catch {
    return { mini: false, closed: [] }
  }
}

export function writeMenuState(state, storage = () => window.localStorage) {
  try {
    storage().setItem(MENU_STATE_KEY, JSON.stringify({ mini: state.mini, closed: state.closed }))
  } catch {
    // 瀏覽器禁用儲存時略過，只在這次開啟期間有效
  }
}

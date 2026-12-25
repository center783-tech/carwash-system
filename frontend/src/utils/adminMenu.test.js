import { describe, it, expect } from 'vitest'
import { visibleMenu, isCurrentGroup, readMenuState, writeMenuState, MENU_STATE_KEY } from './adminMenu'

const auth = (role) => ({
  isAdmin: ['ADMIN', 'MANAGER', 'STAFF'].includes(role),
  isHeadquarters: role === 'ADMIN',
  canManage: role === 'ADMIN' || role === 'MANAGER'
})
const paths = (role) => visibleMenu(auth(role)).flatMap((g) => g.items.map((i) => i.to.replace('/admin/', '')))

const STAFF = ['dashboard', 'reservations', 'walk-in-orders', 'services', 'zones', 'closed-dates', 'employees', 'security', 'coupons']

describe('各角色看得到的項目', () => {
  it('店員沒有帳號管理、營收報表、分店管理', () => {
    expect(paths('STAFF').sort()).toEqual([...STAFF].sort())
  })
  it('店長多了帳號管理與營收報表，沒有分店管理', () => {
    expect(paths('MANAGER').sort()).toEqual([...STAFF, 'accounts', 'reports'].sort())
  })
  it('總部看得到全部（總班表除外）', () => {
    expect(paths('ADMIN').sort()).toEqual([...STAFF, 'accounts', 'reports', 'branches'].sort())
  })
  it('一般員工只有總班表', () => {
    expect(paths('EMPLOYEE')).toEqual(['schedule'])
    expect(visibleMenu(auth('EMPLOYEE'))).toHaveLength(1)
  })
})

it('認得目前頁面在哪個分類', () => {
  const current = visibleMenu(auth('ADMIN')).filter((g) => isCurrentGroup(g, '/admin/zones'))
  expect(current.map((g) => g.id)).toEqual(['store'])
})

describe('開合狀態', () => {
  const memory = () => {
    const data = new Map()
    const storage = { getItem: (k) => data.get(k) ?? null, setItem: (k, v) => data.set(k, v) }
    return () => storage
  }

  it('存了之後讀得回來', () => {
    const storage = memory()
    writeMenuState({ mini: true, closed: ['store'] }, storage)
    expect(readMenuState(storage)).toEqual({ mini: true, closed: ['store'] })
  })
  it('沒存過、內容壞掉都用預設', () => {
    const storage = memory()
    expect(readMenuState(storage)).toEqual({ mini: false, closed: [] })
    for (const bad of ['{', 'null', '5', '{"mini":"yes","closed":"store"}']) {
      storage().setItem(MENU_STATE_KEY, bad)
      expect(readMenuState(storage)).toEqual({ mini: false, closed: [] })
    }
  })
  it('localStorage 被禁用時不會出錯', () => {
    const blocked = () => { throw new Error('SecurityError') }
    expect(readMenuState(blocked)).toEqual({ mini: false, closed: [] })
    expect(() => writeMenuState({ mini: true, closed: [] }, blocked)).not.toThrow()
  })
})

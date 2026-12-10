import { describe, it, expect, beforeEach } from 'vitest'
import {
  getAdminBranchId, setAdminBranchId, getMemberBranchId, setMemberBranchId
} from './branchContext'

// node 環境沒有 localStorage，用最簡單的假物件
beforeEach(() => {
  const store = new Map()
  globalThis.localStorage = {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, v),
    removeItem: (k) => store.delete(k)
  }
})

describe('branchContext', () => {
  it('後台與會員端各存各的', () => {
    setAdminBranchId(2)
    setMemberBranchId(3)
    expect(getAdminBranchId()).toBe(2)
    expect(getMemberBranchId()).toBe(3)
  })

  it('設 null 代表清除', () => {
    setAdminBranchId(2)
    setAdminBranchId(null)
    expect(getAdminBranchId()).toBeNull()
  })

  it('localStorage 不能用時不丟錯', () => {
    globalThis.localStorage = { getItem() { throw new Error('blocked') }, setItem() { throw new Error('blocked') } }
    expect(getAdminBranchId()).toBeNull()
    expect(() => setAdminBranchId(1)).not.toThrow()
  })
})

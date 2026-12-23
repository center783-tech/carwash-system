import { describe, expect, it } from 'vitest'
import {
  getPasswordConfirmationError,
  PASSWORD_CONFIRMATION_MISMATCH,
  PASSWORD_CONFIRMATION_REQUIRED
} from './passwordConfirmation'

describe('getPasswordConfirmationError', () => {
  it('accepts matching passwords', () => {
    expect(getPasswordConfirmationError('NewPassword123', 'NewPassword123')).toBe('')
  })

  it('requires a confirmation and rejects a mismatch', () => {
    expect(getPasswordConfirmationError('NewPassword123', '')).toBe(PASSWORD_CONFIRMATION_REQUIRED)
    expect(getPasswordConfirmationError('NewPassword123', 'OtherPassword123')).toBe(PASSWORD_CONFIRMATION_MISMATCH)
  })

  it('rechecks confirmation whenever the new password changes', () => {
    const password = 'NewPassword123'
    const confirmation = 'NewPassword123'
    expect(getPasswordConfirmationError(password, confirmation)).toBe('')
    expect(getPasswordConfirmationError('ChangedPassword123', confirmation)).toBe(PASSWORD_CONFIRMATION_MISMATCH)
  })
})

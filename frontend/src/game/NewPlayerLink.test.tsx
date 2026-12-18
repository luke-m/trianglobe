import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, test, vi } from 'vitest'
import { getDeviceId } from './deviceId'
import { NewPlayerLink } from './NewPlayerLink'

afterEach(() => {
  vi.unstubAllEnvs()
  vi.unstubAllGlobals()
})

test('in the dev server it forgets the device id and reloads (AC 14a)', async () => {
  vi.stubEnv('NODE_ENV', 'development')
  const reload = vi.fn()
  vi.stubGlobal('location', { ...window.location, reload })
  const before = getDeviceId()

  render(<NewPlayerLink />)
  await userEvent.click(screen.getByRole('button', { name: /new player/i }))

  expect(reload).toHaveBeenCalled()
  expect(getDeviceId()).not.toBe(before)
})

test('outside the dev server it renders nothing (AC 14a)', () => {
  vi.stubEnv('NODE_ENV', 'production')

  const { container } = render(<NewPlayerLink />)

  expect(container).toBeEmptyDOMElement()
})

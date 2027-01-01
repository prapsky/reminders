// @vitest-environment jsdom
import { createElement, useEffect } from 'react'
import { createRoot } from 'react-dom/client'
import { expect, test } from 'vitest'

// Proves the scheduler stand-in of test-setup.ts: without it, the timer below runs before the effect.
test('a timer a test waits for never fires between a render and its effects', async () => {
  let ran = false
  function Page() {
    useEffect(() => {
      ran = true
    }, [])
    return null
  }
  const seen = await new Promise<boolean>((done) => {
    // Started from `setImmediate`, Node runs due timers before the next `setImmediate`: a busy machine, every time.
    setImmediate(() => {
      createRoot(document.createElement('div')).render(createElement(Page))
      setTimeout(() => done(ran), 0)
      const due = Date.now() + 5
      while (Date.now() < due);
    })
  })

  expect(seen).toBe(true)
})

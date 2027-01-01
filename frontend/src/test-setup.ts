// jsdom has no modal dialogs. A stand-in for `showModal`, and for the Escape key that closes one in a browser.
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  this.open = true
  this.addEventListener('keydown', (event) => {
    if (event.key !== 'Escape') return
    this.open = false
    this.dispatchEvent(new Event('close'))
  })
}

// React runs each render and, after it, the effects (redirect, title, focus, the token taken out of the
// address) as separate `setImmediate` tasks, while a test waits with `setTimeout(0)`. Node does not order
// those two, so on a busy machine a test could look between a page and its effects. React's scheduler keeps
// the `setImmediate` it finds when it loads: given microtasks, it is done before any timer fires.
const { setImmediate } = globalThis
globalThis.setImmediate = queueMicrotask as unknown as typeof globalThis.setImmediate
await import('react-dom/client')
globalThis.setImmediate = setImmediate

export {}

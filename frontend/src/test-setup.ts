// jsdom has no modal dialogs. A stand-in for `showModal`, and for the Escape key that closes one in a browser.
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  this.open = true
  this.addEventListener('keydown', (event) => {
    if (event.key !== 'Escape') return
    this.open = false
    this.dispatchEvent(new Event('close'))
  })
}

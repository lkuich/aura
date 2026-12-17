// Aura · 2026-12-16. Optional design study. Shares the existing prototype's fixtures and workspace.
let alertThread = null
let alertTimer

function reviewHeight() {
  return innerHeight < 480 ? 48 : 84
}

function setupReview() {
  document.title = 'Aura · Home & calls'
  document.head.insertAdjacentHTML('beforeend', '<link rel="stylesheet" href="ambient.css">')
  document.body.insertAdjacentHTML('beforeend', `
    <svg hidden aria-hidden="true">
      <symbol id="whatsapp" viewBox="0 0 24 24">
        <path d="M3.7 17.4A10 10 0 1 1 7 20.6L2 22Z"/>
        <path fill="currentColor" stroke="none" d="M8.3 6.7c.5 0 .8.1 1 .6l1 2.4q.2.5-.9 1.6a8 8 0 0 0 3.8 3.5c.6-.6 1.1-1.7 1.7-1.4l2.3 1.1c.9.4.1 2.5-1.5 2.9-3.8 1-10.7-6.1-8.8-9.6.4-.7.9-1.1 1.4-1.1"/>
      </symbol>
      <symbol id="messenger" viewBox="0 0 24 24">
        <path d="M5.3 18.9C3.1 17 2 14.6 2 11.7 2 6.2 6.3 2 12 2s10 4.2 10 9.7-4.3 9.7-10 9.7q-1.4 0-3-.4l-3.7 1.4Z"/>
        <path fill="currentColor" stroke="none" d="m5.7 15.3 4.8-6.4 3.4 2.4 4.5-3-4.7 6.4-3.5-2.4Z"/>
      </symbol>
      <symbol id="message-square" viewBox="0 0 24 24">
        <path d="M7 3h10a5 5 0 0 1 5 5v5a5 5 0 0 1-5 5h-6l-6.5 4v-4.7A5 5 0 0 1 2 13V8a5 5 0 0 1 5-5Z"/>
        <path d="M7.5 9h9m-9 3.5h6"/>
      </symbol>
    </svg>
    <nav class="review" aria-label="Preview scenarios">
      <button data-preview="home">Home</button>
      <button data-preview="apps">Split view</button>
      <span></span>
      <button data-preview="message">Message <kbd>N</kbd></button>
      <button data-preview="ring">Incoming call <kbd>I</kbd></button>
      <button data-preview="active">Active call</button>
      <span></span>
      <button data-preview="photo">Wallpaper</button>
    </nav>`)
  state.background = 'silk'
  unread.add(2)
  $('.review').addEventListener('click', e => {
    const demo = e.target.closest('button')?.dataset.preview
    if (!demo) return
    if (demo === 'home' || demo === 'apps') return act(demo)
    if (demo === 'message') return showAlert()
    if (demo === 'photo') {
      act('home')
      return act('background')
    }
    if (demo === 'ring' && state.call) act('hangup')
    act('incoming')
    if (demo === 'active' && state.call.ringing) act('answer')
  })
}

function syncReview() {
  const active = state.call?.ringing ? 'ring' : state.call ? 'active' : alertThread !== null ? 'message' : ''
  for (const b of $('.review').querySelectorAll('button')) {
    const id = b.dataset.preview
    b.setAttribute('aria-pressed', id === (state.home ? 'home' : 'apps') || id === active)
    if (id === 'message') b.disabled = !!state.call
  }
  $('.signals').inert = state.quiet
}

const signalIcons = ['whatsapp', 'message-square', 'messenger']
function messageIcons() {
  return `<div class="signals" role="group" aria-label="Unread messages">
    ${signalIcons.map((glyph, i) => unread.has(i)
      ? button('notify:' + i, threads[i][1] + ' from ' + threads[i][0], icon(glyph, 42), i === alertThread ? 'arriving' : '')
      : '').join('')}</div>`
}

function showAlert() {
  if (state.call) return
  hideAlert()
  if (state.video) stopVideo()
  state.overlay = ''
  state.quiet = false
  alertThread = 0
  unread.add(alertThread)
  render()
  alertTimer = setTimeout(hideAlert, 7500)
}

function hideAlert() {
  clearTimeout(alertTimer)
  alertThread = null
  const event = $('.dock-event.message')
  if (event?.contains(document.activeElement)) $('#dock [data-action="open:messages"]').focus()
  event?.remove()
  $('.signals .arriving')?.classList.remove('arriving')
  syncReview()
}

function dockEvent() {
  const call = state.call
  if (call && !state.home && !state.video && state.panes.includes('phone')) return ''
  if (!call && alertThread === null) return ''
  if (!call) {
    const [name, service] = threads[alertThread]
    return `<div class="dock-event message">
      ${button('notify:' + alertThread, 'Open message from ' + name,
        icon(signalIcons[alertThread], 44) + `<span role="status"><b>${name}</b>${service}</span>`)}
      ${button('hideAlert', 'Dismiss notification', icon('x', 30))}
    </div>`
  }
  const { name, photo } = caller(call.number)
  const status = call.ringing ? 'Incoming call' : `${call.muted ? 'Muted · ' : ''}<time class="call-time">${duration(call.elapsed)}</time>`
  return `<div class="dock-event ${call.ringing ? 'ringing' : 'connected'}">
    ${button('open:phone', 'Open call with ' + name, (call.ringing ? art(photo) : eq) +
      `<span><b>${name}</b>${status}</span>`)}
    ${call.ringing ? button('answer', 'Answer', icon('phone', 36)) :
      button('mute', call.muted ? 'Unmute' : 'Mute', icon('mic'), call.muted ? 'muted' : '')}
    ${button('hangup', call.ringing ? 'Decline' : 'End call', icon('phone', 36))}
  </div>`
}

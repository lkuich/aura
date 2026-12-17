// Local fixtures. No device, provider sessions, account data or network requests.
const catalog = {
  nav: ['Navigation', 'navigation'],
  music: ['Music', 'audio-lines'],
  messages: ['Messages', 'message-circle-more'],
  phone: ['Phone', 'phone'],
  yt: ['YouTube', 'youtube']
}
const tracks = [
  ['Silver Current', 'Mira Vale', 'tide', 242],
  ['Afterglow', 'Mira Vale', 'afterglow', 242],
  ['First Light', 'Jonas Ellis', 'light', 208],
  ['Still City', 'Noah Grey', 'city', 231]
]
const playlists = [
  ['All tracks', tracks.map((_, i) => i)],
  ['Favorites', [0, 2]],
  ['Night Drive', [3, 1, 0]],
  ['Morning Light', [2, 0]]
]
const favorites = playlists[1][1]
const videos = [
  ['Form  ·  Light Studies', 'Studio Forma  ·  84K views', 'form', 381],
  ['A week in the Dolomites', 'Slow Atlas  ·  219K views', 'lake', 842],
  ['Midnight Sessions  /  Live', 'Fieldwork  ·  46K views', 'studio', 2295]
]
const threads = [
  ['Maya Chen', 'WhatsApp', 'maya', '7:42', ['We just arrived at the restaurant.', 'I’ll see you in a few minutes.', 'The table is by the window.']],
  ['Alex Rivera', 'Google Messages  ·  RCS', 'alex', '7:40', ['How did the photos turn out?', 'I’ll send them.', 'I saved a spot on the terrace.']],
  ['Sophie Park', 'Facebook Messenger', 'sophie', '7:26', ['Are you around this weekend?', 'Sunday works.', 'Coffee at ten?']],
  ['Elliot West', 'Google Messages  ·  SMS', 'elliot', '6:51', ['Made it to Vancouver!', 'How was the drive?', 'We took the scenic route.']]
]
const contacts = threads.map(([name,, photo], i) => ({ name, photo, number: '604555013' + i }))
const formatNumber = number => number.replace(/^(\d{3})(\d{3})(\d{4})$/, '($1) $2-$3')
const caller = number => contacts.find(c => c.number === number) ?? { name: formatNumber(number) }
const recentCalls = [
  [contacts[0].number, 'Incoming · 7:35 PM'],
  [contacts[2].number, 'Missed · 6:18 PM'],
  [contacts[1].number, 'Outgoing · 3:52 PM'],
  [contacts[3].number, 'Incoming · Yesterday']
]
const routes = [
  ['Canada Place', 'W Georgia St', '350 m', 6, '2.4 km', 'L689 348 Q684 339 695 332 L861 232 Q879 221 890 207 L939 148', 'corner-up-right'],
  ['Waterfront', 'W Pender St', '500 m', 9, '3.1 km', 'L721 402 L930 277 L1030 432 L1100 392 L1164 465', 'corner-up-right'],
  ['Art Gallery', 'Robson St', '200 m', 4, '1.6 km', 'L710 384 L580 462 L525 412', 'corner-up-left']
]
const photoNames = {featured:'Mountains', valley:'Valley', night:'Night', lake:'Lake', shore:'Shore'}
const gallery = Object.keys(photoNames)
let localPhoto
const escapeHTML = text => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;')
const quickReplies = ['On my way', 'Thanks!', 'See you soon']
const suggested = new Map()
const replies = () => suggested.get(state.thread) || quickReplies
const unread = new Set([0, 1])
const state = {
  home: true, quiet: false, panes: ['nav', 'music'], large: 0, expanded: false, dockRevealed: false, overlay: '',
  primary: 0, interruption: null, parked: true,
  background: 'featured', album: ['featured', 'valley', 'night'], selected: [],
  thread: 0, list: true, route: 0, pan: [0, 0], tab: 0,
  phoneTab: 'Recents', digits: '', call: null,
  index: 0, playlist: 0, browsing: 0, playing: true, elapsed: 71, video: null
}

const ambient = new URLSearchParams(location.search).has('ambient')
const layoutKey = 'aura.workspace'
const expansionEnabled = false // Keep 90/10 dormant, as in AuraWorkspace.
try {
  const saved = !ambient && JSON.parse(localStorage.getItem(layoutKey))
  if (Array.isArray(saved?.panes) && saved.panes.length === 2 &&
      saved.panes.every(id => typeof id === 'string' && Object.hasOwn(catalog, id)) &&
      saved.panes[0] !== saved.panes[1] && [0, 1].includes(saved.large) &&
      typeof saved.expanded === 'boolean' && typeof saved.home === 'boolean') {
    if (Array.isArray(saved.album)) {
      const album = gallery.filter(id => saved.album.includes(id))
      if (album.length) {
        state.album = album
        state.background = album.includes(saved.background) ? saved.background : album[0]
      }
    }
    const { panes, large, expanded, home } = saved
    const primary = [0, 1].includes(saved.primary) ? saved.primary : panes.includes('nav') ? panes.indexOf('nav') : large
    Object.assign(state, { panes, primary, large, expanded: expansionEnabled && expanded, home })
  }
} catch {
  // Local previews can run with browser storage disabled or stale.
}
function saveLayout() {
  if (ambient) return
  const { panes, large, expanded, home } = state.interruption?.previous ?? state
  const { primary } = state
  try {
    const album = state.album.filter(id => id !== 'local')
    localStorage.setItem(layoutKey, JSON.stringify({ panes, primary, large, expanded, home, album, background:state.background }))
  } catch {
    // The in-memory layout still works when storage is unavailable.
  }
}

const $ = (selector, root = document) => root.querySelector(selector)
const display = $('#display')
const deck = $('#apps')
const overlay = $('#overlay')
const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)')
const icon = (id, size = 34) => `<svg aria-hidden="true" class="icon ${id}" width="${size}" height="${size}"><use href="#${id}"/></svg>`
const button = (action, label, content, cls = '') =>
  `<button data-action="${action}" aria-label="${label}" title="${label}" class="${cls}">${content}</button>`
const art = (image, cls = '') => `<img class="${cls}" draggable="false" alt="" src="assets/${image}.jpg">`
const photoArt = id => id === 'local' ? `<img alt="" src="${localPhoto}">` : art(id)
const duration = n => `${Math.floor(n / 60)}:${String(n % 60).padStart(2, '0')}`
const loop = (id, play) => `<video muted playsinline loop ${play ? 'autoplay' : ''} poster="assets/${id}.jpg" src="assets/${id}.mp4"></video>`
const song = () => tracks[state.index]
const eq = '<span class="eq" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></span>'
const seek = (max, value, video = false) => `<input type="range" aria-label="Seek ${video ? 'video' : 'audio'}" data-seek="${video ? 'video' : 'audio'}" min="0" max="${max}" value="${value}">`
function controls() {
  return `<div class="controls">
    ${button('prev', 'Previous track', icon('skip-back', 36))}
    ${button('toggle', state.playing ? 'Pause' : 'Play', icon(state.playing ? 'pause' : 'play', 43))}
    ${button('next', 'Next track', icon('skip-forward', 36))}
  </div>`
}
function dashboard() {
  const [title, artist, cover, length] = song()
  const live = state.background === 'silk'
  const note = threads[0]
  return `<button class="wallpaper" data-action="quiet" aria-label="Hide dashboard controls" aria-keyshortcuts="B">
      ${live ? loop('silk', !reduceMotion.matches && state.home) : photoArt(state.background)}
    </button>
    <div class="glance">
      <div class="time">7:42 <small>PM</small></div>
      <div>Saturday, September 12</div>
      <div class="weather">${icon('cloud-sun', 55)} 18° <span>Vancouver</span></div>
    </div>
    ${eq}
    ${ambient ? messageIcons() : unread.has(0) ? button('notify', 'Read message from Maya', `${avatar(0)}<span><b>${note[0]}</b>${note[4][2]}</span><small>now</small>`, 'notification') : ''}
    <div class="now">
      <div class="caption">${icon('spotify')} ${ambient ? 'Spotify' : 'Now playing'} ${eq}</div>
      ${button('open:music', 'Open player', `${art(cover)}<span><strong>${title}</strong>${artist}</span>`, 'now-track')}
      ${seek(length, state.elapsed)}${controls()}
    </div>`
}
function navigation() {
  const [place, road, distance, time, km, path, turn] = routes[state.route]
  return `<div class="map" aria-label="Mock route to ${place}">
    <div class="terrain" style="translate:${state.pan[0]}px ${state.pan[1]}px">
      <svg viewBox="0 0 1560 930" aria-hidden="true"><path d="M830 588 L750 450 ${path}" fill="none" stroke="#68e9da" stroke-linecap="round" stroke-linejoin="round" stroke-width="14"/></svg>
      <span class="position">${icon('navigation', 35)}</span>
    </div>
    ${button('directions', 'Route to ' + place, `${icon(turn, 57)}<span><strong>${distance}</strong>${road}</span>`, 'turn')}
    ${button('directions', 'Find destination', icon('search'), 'round search')}
    ${button('center', 'Recenter map', icon('locate-fixed'), 'round center')}
    ${button('directions', 'Change route', `<strong>${time} min</strong><span>${km}<br>7:${42 + time} PM</span>`, 'eta')}
    <div class="map-credit">${icon('circle-dot', 22)} mapbox</div>
  </div>`
}
function trackRow(i) {
  const [name, by, image, len] = tracks[i]
  const active = state.index === i
  return button('track:' + i, name, `${art(image)}<span><b>${name}</b>${by}</span>${active ? eq : duration(len)}`, active ? 'selected' : '')
}
function music() {
  const [title, artist, cover, length] = song()
  const liked = favorites.includes(state.index)
  const [name, queue] = playlists[state.playlist]
  return `<div class="player ${cover === 'afterglow' ? 'warm' : ''}">
    <header aria-label="Spotify">${icon('spotify', 39)}${eq}
      ${button('playlists', 'Playlists and favorites', icon('list-music') + 'Library')}
      ${button('favorite', liked ? 'Remove from favorites' : 'Add to favorites', icon('heart'), liked ? 'liked' : '')}
      ${button('search:music', 'Search Spotify', icon('search'))}
    </header>
    <div class="record">
      ${art(cover)}<strong>${title}</strong><span>${artist}</span>
      ${seek(length, state.elapsed)}${controls()}
    </div>
    <div class="queue songs"><div class="caption">${state.playlist ? name : 'Your queue'}</div>${queue.map(trackRow).join('')}</div>
  </div>`
}
function avatar(i) {
  return `<span class="avatar">${art(threads[i][2])}<i>${icon(i ? 'message-circle-more' : 'phone', 18)}</i></span>`
}
function messages() {
  const [name, service,,, history] = threads[state.thread]
  return `<div class="inbox ${state.list ? '' : 'reading'}">
    <div class="contacts">
    ${threads.map(([contact, app,, time], i) =>
      button('thread:' + i, contact, `${avatar(i)}<span><b>${contact}</b>${app}</span><small>${time} PM${unread.has(i) ? '<i class="dot"></i>' : ''}</small>`, !state.list && i === state.thread ? 'selected' : '')
    ).join('')}</div>
    <div class="thread">
      <header>${button('inbox', 'Back to Messages', icon('chevron-left'))}${avatar(state.thread)}<b>${name}</b><span class="service">${service}</span></header>
      <div class="bubbles" role="log">${history.map((msg, i) => `<div class="${i === 1 || i > 2 ? 'mine' : ''}">${escapeHTML(msg)}</div>`).join('')}</div>
      <div class="replies">${button('compose', 'Reply with ChatGPT', '<img src="assets/chatgpt.svg" width="34" height="34" alt="">', 'dictate')}
        <div class="reply-pills">${replies().map((r, i) => button('reply:' + i, escapeHTML(r), escapeHTML(r))).join('')}</div>
      </div>
    </div>
  </div>`
}
function phone() {
  const { call, digits, phoneTab, parked } = state
  if (call) {
    const { name, photo } = caller(call.number)
    return `<div class="in-call">
      ${photo ? art(photo, 'avatar') : icon('phone', 80)}
      <strong>${name}</strong>
      <div>${call.ringing ? 'Incoming call' : `${call.muted ? 'Muted' : 'On call'} · <time class="call-time">${duration(call.elapsed)}</time>`}</div>
      <div class="call-actions">
        ${call.ringing ? button('answer', 'Answer', icon('phone') + 'Answer') :
          button('mute', call.muted ? 'Unmute' : 'Mute', icon('mic') + (call.muted ? 'Unmute' : 'Mute'), call.muted ? 'selected' : '')}
        ${button('hangup', call.ringing ? 'Decline' : 'End call', icon('phone') + (call.ringing ? 'Decline' : 'End call'))}
      </div>
    </div>`
  }
  const rows = phoneTab === 'Contacts'
    ? [...contacts].sort((a, b) => a.name.localeCompare(b.name)).map(c => [c.number, formatNumber(c.number)])
    : recentCalls
  const tabs = parked ? ['Recents', 'Contacts', 'Keypad'] : ['Recents', 'Contacts']
  return `<div class="dialer ${phoneTab === 'Keypad' ? 'dialing' : ''}">
    <div class="phone-tabs">${tabs.map(label => button('phoneTab:' + label, label, label, label === phoneTab ? 'selected' : '')).join('')}${button('findContact', 'Find a contact', icon('search', 31))}</div>
    <div class="call-list">${rows.map(([number, detail]) => {
      const { name, photo } = caller(number)
      return button('call:' + number, 'Call ' + name,
        `${photo ? art(photo, 'avatar') : icon('phone', 48)}<span><b>${name}</b>${detail}</span>${icon('phone', 30)}`)
    }).join('')}</div>
    ${parked ? `<div class="keypad">
      <div class="number"><button data-action="number" aria-label="Dictate phone number"><output aria-label="Number">${formatNumber(digits)}</output></button>${digits ? button('erase', 'Delete last digit', icon('backspace')) : ''}</div>
      ${[...'123456789*0#'].map(d => button('digit:' + d, d, d)).join('')}
      <button data-action="dial" ${digits ? '' : 'disabled'}>${icon('phone', 32)} Call</button>
    </div>` : ''}
  </div>`
}
function youtube() {
  const heading = icon('youtube', 49)
  const current = state.video
  if (current && state.parked) {
    const [title,, image, length] = videos[current.id]
    return `<div class="cinema ${current.playing ? '' : 'paused'}">
      ${image === 'form' ? loop(image, current.playing) : art(image)}
      <header>${button('end', 'Back to library', icon('chevron-left', 46))}${heading}</header>
      <div class="video-controls"><strong>${title}</strong><div>
      ${button('watch', current.playing ? 'Pause video' : 'Play video', icon(current.playing ? 'pause' : 'play', 40))}
      <time>${duration(current.elapsed)}</time>${seek(length, current.elapsed, true)} ${duration(length)}
      </div></div></div>`
  }
  const tabs = ['Home', 'Subscriptions', 'Library']
  const choices = [[0,1,2],[2,0],[1,0]]
  return `<div class="library">
    <header>${heading}${button('search:yt', 'Search YouTube', icon('search'))}</header>
    <div class="tabs">${tabs.map((label, i) =>
      button('filter:' + i, label, label, i === state.tab ? 'selected' : '')
    ).join('')}</div>
    <div class="tiles">${choices[state.tab].map(i => {
      const [name, by, image, len] = videos[i]
      return button('media:' + i, name, `<div class="poster">
        ${art(image)}${image === 'form' ? '<b>FORM</b>' : ''}
        <span>${icon(state.parked ? 'play' : 'lock', 25)}</span>
        <small>${duration(len)}</small></div><strong>${name}</strong><span>${state.parked ? by : 'Available when parked'}</span>`)
    }).join('')}</div></div>`
}
function dock() {
  const active = state.home ? 'home' : state.video ? 'yt' : state.panes[state.large]
  const companion = !state.home && !state.video && !state.expanded && state.panes[1 - state.large]
  const highlight = id => id === active ? 'active' : id === companion ? 'companion' : ''
  return `${button('home', 'Home', icon('house', 39), state.home ? 'dock-home active' : 'dock-home')}
    ${ambient ? dockEvent() : ''}
    <div class="shortcuts" role="group" aria-label="App shortcuts">
      ${Object.entries(catalog).map(([id, [name, glyph]]) => id === 'phone' && state.call && !ambient
        ? button('open:phone', 'Return to call', icon('phone', 34) + (state.call.ringing ? 'Call' : `<time class="call-time">${duration(state.call.elapsed)}</time>`), 'calling ' + highlight(id))
        : button('open:' + id, name,
        icon(glyph, id === 'yt' ? 45 : 40) + (id === 'messages' && unread.size ? '<i class="dot"></i>' : ''), highlight(id))).join('')}
    </div>
    ${button('scroll:left', 'Scroll dock left', icon('chevron-left', 28), 'scroll left')}
    ${button('scroll:right', 'Scroll dock right', icon('chevron-right', 28), 'scroll right')}
    <div class="status">
      ${button('parking', 'Toggle simulated parking status', (state.parked ? icon('square-parking', 30) : icon('lock', 26)) + (state.parked ? 'Parked' : 'Driving'))}
      ${icon('signal', 28)}${icon('wifi', 29)}${icon('battery-full', 38)}<b>7:42</b>
    </div>`
}
function updateArrows() {
  const row = $('.shortcuts')
  $('#dock .left').disabled = row.scrollLeft <= 1
  $('#dock .right').disabled = row.scrollLeft + row.clientWidth >= row.scrollWidth - 1
}
function panel() {
  const close = button('close', 'Close', icon('x'), 'round')
  if (state.overlay === 'playlists') {
    const [name, ids] = playlists[state.browsing]
    return `<div class="modal collection">
      <header>${icon('spotify', 39)} Library ${close}</header>
      <div class="browse">
        <div>${playlists.map(([title, list], i) => button('playlist:' + i, title,
          `${icon(i === 1 ? 'heart' : 'list-music', 32)}${title}<small>${list.length}</small>`, i === state.browsing ? 'selected' : '')).join('')}</div>
        <div class="songs" aria-label="${name}">${ids.map(trackRow).join('') || '<p>Tap the heart on a track to save it here.</p>'}</div>
      </div>
    </div>`
  }
  if (state.overlay === 'search:music' || state.overlay === 'search:yt') {
    const audio = state.overlay === 'search:music'
    const items = audio ? tracks : videos
    const creators = [...new Set(items.map(([, by]) => by.split('·')[0].trim()))]
    const label = audio ? 'Songs or artists' : 'Videos or channels'
    return `<div class="modal collection">
      <header>${icon(audio ? 'spotify' : 'youtube', 42)}
        <input type="search" id="media-search" inputmode="none" autocomplete="off" placeholder="${label}" aria-label="${label}">${close}
      </header>
      <div class="browse">
        <div>${creators.map(creator => button('suggest', creator, icon('search', 27) + creator)).join('')}</div>
        <div class="songs">${items.map(([title, by, image, length], i) => audio ? trackRow(i) :
          button('media:' + i, title, `${art(image)}<span><b>${title}</b>${by}</span>${state.parked ? duration(length) : icon('lock', 30)}`)).join('')}
          <p hidden>No matches. Try another search.</p>
        </div>
      </div>
    </div>`
  }
  if (['findContact', 'number', 'compose'].includes(state.overlay)) {
    const title = {findContact: 'Find a contact', number: 'Enter phone number', compose: 'Reply to ' + contacts[state.thread].name}[state.overlay]
    return `<div class="modal entry"><header>${title}${close}</header>
      <form id="entry-form">
        <input id="entry" aria-label="${title}" placeholder="${state.overlay === 'compose' ? 'Your message' : 'Name or number'}" maxlength="${state.overlay === 'compose' ? 240 : 40}" autocomplete="off">
        <button type="submit" aria-label="Review">${icon('arrow-up')}</button>
      </form>
      ${state.overlay === 'compose' ? '' : contacts.map((c,i) => button('previewCall:' + i, 'Review call to ' + c.name, art(c.photo) + c.name + `<small>${c.number}</small>`)).join('')}
    </div>`
  }
  if (state.overlay === 'directions') {
    return `<div class="modal directions"><header>${icon('map-pin')} Destinations ${close}</header>
      <input id="search" type="search" placeholder="Search Vancouver" aria-label="Search destinations" autocomplete="off">
      ${routes.map(([name, road,, time, km], i) => button('route:' + i, name,
        `${icon('route')} <span><b>${name}</b>via ${road}</span>${time} min · ${km}`, i === state.route ? 'selected' : '')).join('')}
      <p hidden>No matching places</p></div>`
  }
  if (state.overlay === 'layout') {
    const preferred = state.panes[state.primary]
    return `<div class="modal preferences">
      <header>Preferred app ${close}</header>
      <div class="choices">${Object.entries(catalog).map(([id, [name, glyph]]) =>
        button('prefer:' + id, name, icon(glyph, 46) + name, id === preferred ? 'selected' : '')
      ).join('')}</div>
      <div class="side-choice">Keep ${catalog[preferred][0]} on the
        ${['Left', 'Right'].map((side, i) => button('side:' + i, side, side, state.primary === i ? 'selected' : '')).join('')}
      </div>
    </div>`
  }
  const edit = state.overlay === 'album'
  const browse = state.overlay === 'gallery'
  const options = edit || browse ? gallery : state.album
  return `<div class="modal photos">
    <header>${edit ? 'Edit featured' : browse ? 'Gallery' : 'Featured'}
    ${edit ? button('save', 'Save selection', 'Save (' + state.selected.length + ')', 'accent') :
      browse ? button('album', 'Edit featured', 'Edit featured') + button('pick', 'Choose photo', icon('plus', 30) + 'Choose photo', 'accent') :
      button('layout', 'App layout', 'App layout') + button('gallery', 'Gallery', icon('images', 32) + 'Gallery', 'accent')}
    ${close}</header>
    <div class="options" style="--columns:${Math.min(options.length,3)}">
    ${options.map(id => {
      const chosen = edit ? state.selected.includes(id) : state.background === id
      return `<button data-action="${edit ? 'select' : 'wall'}:${id}" aria-label="${photoNames[id]}" aria-pressed="${chosen}">
        ${photoArt(id)}${chosen ? icon('check') : ''}</button>`
    }).join('')}</div></div>`
}
function pickPhoto() {
  const picker = document.createElement('input')
  picker.type = 'file'
  picker.accept = 'image/*'
  picker.onchange = async () => {
    const file = picker.files[0]
    if (!file) return
    const image = new Image()
    image.src = URL.createObjectURL(file)
    try {
      await image.decode()
    } catch {
      URL.revokeObjectURL(image.src)
      if (state.overlay === 'gallery') $('[data-action="pick"]').textContent = 'Try another photo'
      return
    }
    if (!state.parked || state.overlay !== 'gallery') return URL.revokeObjectURL(image.src)
    if (localPhoto) URL.revokeObjectURL(localPhoto)
    else gallery.push('local')
    localPhoto = image.src
    photoNames.local = 'My photo'
    act('wall:local')
  }
  picker.click()
}
function progress() {
  for (const range of document.querySelectorAll('[data-seek]')) {
    const video = range.dataset.seek === 'video'
    const elapsed = video ? state.video.elapsed : state.elapsed
    range.value = elapsed
    range.style.setProperty('--played', 100 * elapsed / range.max + '%')
    if (video) range.previousElementSibling.textContent = duration(elapsed)
  }
}
function syncControls(showVideoControls = false) {
  const expanded = state.parked && state.expanded && !state.home && !state.video
  if (!expanded) state.dockRevealed = false
  const hidden = !(ambient && state.call) && !state.overlay && (expanded ? !state.dockRevealed : !!state.video?.playing && !showVideoControls)
  display.classList.toggle('immersive', hidden)
  display.classList.toggle('quiet', state.quiet)
  display.classList.toggle('driving', !state.parked)
  $('.wallpaper').ariaLabel = state.quiet ? 'Show dashboard controls' : 'Hide dashboard controls'
  $('.now').inert = state.quiet
  if (ambient) syncReview()
  $('#dock').inert = hidden || (state.parked && state.quiet)
  $('#reveal').hidden = !hidden
  $('#reveal').ariaLabel = state.video ? 'Show dock and video controls' : 'Show dock'
}
function layout() {
  display.classList.toggle('show-apps', !state.home)
  deck.classList.toggle('right', state.large === 1)
  deck.classList.toggle('expanded', state.expanded && !state.video)
  deck.querySelectorAll('.pane').forEach((pane, side) => {
    pane.classList.toggle('resizable', !state.video && !state.expanded && (side !== state.large || expansionEnabled))
    const preview = state.expanded && !state.video && side !== state.large
    pane.firstElementChild.inert = preview
    const strip = $('.strip', pane)
    if (strip) strip.hidden = !preview
  })
  $('#home').inert = !state.home || !!state.overlay
  deck.inert = state.home || !!state.overlay
  const offset = $('.shortcuts')?.scrollLeft ?? 0
  $('#dock').innerHTML = dock()
  const row = $('.shortcuts')
  row.scrollLeft = offset
  row.addEventListener('scroll', updateArrows)
  row.addEventListener('wheel', event => {
    if (event.deltaX || event.shiftKey || event.ctrlKey) return
    event.preventDefault()
    row.scrollLeft += event.deltaY
  }, {passive: false})
  updateArrows()
  if (!state.home) state.quiet = false
  syncControls()
}
function render(focus) {
  display.classList.toggle('silent', !state.playing)
  // Keep Silk moving from its current frame when the controls change.
  const silk = ambient && state.background === 'silk' && $('.wallpaper video')
  $('#home').innerHTML = dashboard()
  if (silk) {
    $('.wallpaper video').replaceWith(silk)
    if (state.home && !reduceMotion.matches) silk.play().catch(() => {})
    else silk.pause()
  }
  const views = { nav: navigation, music, messages, phone, yt: youtube }
  // Keep the previous pair and its sizes intact for Back.
  const visible = state.video ? ['yt'] : state.panes
  deck.innerHTML = visible.map((id, side) => {
    const [name, glyph] = catalog[id]
    const strip = button('restore', 'Return to split view with ' + name,
      icon(glyph, 43) + name + icon(side ? 'chevron-left' : 'chevron-right', 32), 'strip ' + id)
    return `<section class="pane" style="view-transition-name: pane-${id}" data-side="${side}" aria-label="${name}">${views[id]()}${state.video ? '' : strip}</section>`
  }).join(button('swap', 'Swap left and right apps', '<i></i>', 'divider'))
  const divider = $('.divider')
  if (divider) divider.disabled = !state.parked
  overlay.hidden = !state.overlay
  overlay.innerHTML = state.overlay ? panel() : ''
  layout()
  const bubbles = $('.bubbles')
  if (bubbles) {
    bubbles.scrollTop = bubbles.scrollHeight
    window.auraVoice?.suggestReplies()
  }
  const save = $('[data-action="save"]')
  if (save) save.disabled = state.selected.length === 0
  progress()
  const clip = $('.cinema video')
  if (clip) clip.addEventListener('loadedmetadata', () => {
    if (state.video && clip.isConnected) clip.currentTime = state.video.elapsed % clip.duration
  }, {once: true})
  if (focus) {
    const scope = state.overlay ? overlay : display
    const next = [...scope.querySelectorAll('button:not(:disabled)')].find(b => b.dataset.action === focus && b.offsetWidth && !b.closest('[inert]'))
    const fallback = state.overlay
      ? $('.options [aria-pressed=true]', overlay) || $('.options button', overlay) || $('input,button:not(:disabled)', overlay)
      : $('#reveal:not([hidden])') || $('#dock .active') || $('#dock button')
    ;(next || fallback).focus({preventScroll: true})
  }
}
function stopVideo() {
  if (!state.video) return
  state.playing = state.video.resume
  state.video = null
}
function playTrack(index) {
  stopVideo()
  Object.assign(state, { index, elapsed: 0, playing: true })
}
function advance(step) {
  const queue = playlists[state.playlist][1]
  playTrack(queue[(queue.indexOf(state.index) + step + queue.length) % queue.length])
}
function openApp(id) {
  const side = state.panes.indexOf(id)
  stopVideo()
  state.expanded = false
  if (side === -1) state.panes[1 - state.primary] = id
  else state.large = side
  state.home = false
  state.quiet = false
  state.overlay = ''
}
function interrupt(id) {
  const { panes, large, expanded, home, quiet, thread, list } = state
  state.interruption = { id, previous: { panes: [...panes], large, expanded, home, quiet, thread, list } }
  openApp(id)
  state.large = state.primary
}
function restoreWorkspace() {
  if (!state.interruption) return
  Object.assign(state, state.interruption.previous)
  state.interruption = null
}
function swapSides(workspace) {
  workspace.panes.reverse()
  workspace.large = 1 - workspace.large
}
function resizePanes(large, expanded, focus) {
  state.large = large
  state.expanded = expanded
  if (state.panes[large] === 'messages' && !state.list && unread.delete(state.thread)) {
    $('.contacts .selected .dot')?.remove()
  }
  saveLayout()
  layout()
  if (focus) $(focus).focus({preventScroll: true})
}
function act(action, keyboard = false, fromVoice = false) {
  if (!fromVoice) window.auraVoice?.beforeAction(action)
  const [type, arg] = action.split(':')
  switch (type) {
    case 'scroll':
      $('.shortcuts').scrollBy({ left: (arg === 'left' ? -1 : 1) * $('.shortcuts').clientWidth, behavior: reduceMotion.matches ? 'instant' : 'smooth' })
      return
    case 'quiet':
      if (ambient && state.call) return
      if (ambient && alertThread !== null) hideAlert()
      state.quiet = !state.quiet
      syncControls()
      return
    case 'home': case 'apps':
      if (type === 'home') restoreWorkspace()
      state.quiet = false
      state.home = type === 'home'
      if (state.home) stopVideo()
      state.overlay = ''
      break
    case 'open': {
      const side = state.panes.indexOf(arg)
      const exiting = state.interruption && side === -1
      if (exiting) restoreWorkspace()
      if (!exiting && side !== -1 && !state.home && !state.video && !state.overlay) {
        return resizePanes(side, false, keyboard && `#dock [data-action="${action}"]`)
      }
      if (arg === 'phone' && !state.panes.includes(arg)) interrupt('phone')
      else openApp(arg)
      break
    }
    case 'swap':
      if (state.home || state.video || !state.parked) return
      swapSides(state)
      if (state.interruption) swapSides(state.interruption.previous)
      state.primary = 1 - state.primary
      break
    case 'expand':
    case 'restore':
      if (state.video) return
      return resizePanes(type === 'expand' ? state.large : 1 - state.large, type === 'expand', keyboard && '#dock .active')
    case 'prefer':
      if (!state.parked || state.overlay !== 'layout') return
      if (state.panes[1 - state.primary] === arg) state.panes.reverse()
      else state.panes[state.primary] = arg
      state.large = state.primary
      state.expanded = false
      break
    case 'side':
      if (!state.parked || state.overlay !== 'layout') return
      if (state.primary !== Number(arg)) state.panes.reverse()
      state.large = state.primary = Number(arg)
      state.expanded = false
      break
    case 'background': case 'gallery': case 'album': case 'layout':
      if (!state.parked || !state.home) return
      state.selected = [...state.album]
      state.overlay = type
      break
    case 'directions': state.overlay = type; break
    case 'close': state.overlay = ({album:'gallery', gallery:'background'})[state.overlay] || ''; break
    case 'pick':
      if (state.parked && state.overlay === 'gallery') pickPhoto()
      return
    case 'wall':
      if (!state.parked || !gallery.includes(arg)) return
      if (!state.album.includes(arg)) state.album.push(arg)
      state.background = arg
      state.overlay = ''
      break
    case 'select':
      if (state.selected.includes(arg)) state.selected = state.selected.filter(id => id !== arg)
      else state.selected.push(arg)
      break
    case 'save':
      if (!state.selected.length) return
      state.album = gallery.filter(id => state.selected.includes(id))
      if (!state.album.includes(state.background)) state.background = state.album[0]
      state.overlay = 'background'
      break
    case 'parking':
      state.parked = !state.parked
      if (!state.parked) stopVideo()
      if (!state.parked && ['layout', 'background', 'gallery', 'album', 'number'].includes(state.overlay)) state.overlay = ''
      if (!state.parked && state.phoneTab === 'Keypad') state.phoneTab = 'Recents'
      break
    case 'route': state.route = Number(arg); state.overlay = ''; state.pan = [0, 0]; break
    case 'center': state.pan = [0, 0]; break
    case 'search': state.overlay = action; break
    case 'playlists':
      state.browsing = state.playlist
      state.overlay = type
      break
    case 'playlist': state.browsing = Number(arg); break
    case 'favorite': {
      const position = favorites.indexOf(state.index)
      if (position < 0) favorites.unshift(state.index)
      else {
        favorites.splice(position, 1)
        if (state.playlist === 1) state.playlist = 0
      }
      break
    }
    case 'track':
      if (state.overlay === 'playlists') state.playlist = state.browsing
      if (state.overlay === 'search:music') state.playlist = 0
      state.overlay = ''
      playTrack(Number(arg))
      break
    case 'next': case 'prev': advance(type === 'next' ? 1 : -1); break
    case 'toggle':
      if (state.video) { stopVideo(); state.playing = true }
      else state.playing = !state.playing
      break
    case 'hideAlert': hideAlert(); return
    case 'notify':
      if (ambient) hideAlert()
      restoreWorkspace()
      openApp('messages')
      state.large = state.panes.indexOf('messages')
      // Fall through to the same selection as an inbox row.
    case 'thread':
      state.list = false
      state.thread = Number(arg || 0)
      unread.delete(state.thread)
      break
    case 'inbox': state.list = true; break
    case 'previewCall': window.auraVoice.reviewCall(Number(arg)); return
    case 'findContact': case 'number': case 'compose':
      if (type === 'number' && !state.parked) return
      state.overlay = type
      break
    case 'reply':
      threads[state.thread][4].push(replies()[Number(arg)])
      suggested.delete(state.thread)
      break
    case 'phoneTab': state.phoneTab = arg; break
    case 'digit':
      if (!state.parked || state.digits.length >= 15 || !/^[0-9*#]$/.test(arg)) return
      state.digits += arg
      break
    case 'erase': state.digits = state.digits.slice(0, -1); break
    case 'incoming': case 'dial': case 'call': {
      const incoming = type === 'incoming'
      const number = incoming ? contacts[1].number : type === 'dial' ? state.digits : arg
      if (!number || state.call || (type === 'dial' && !state.parked)) return
      if (incoming && ambient) {
        hideAlert()
        state.overlay = ''
        state.quiet = false
        stopVideo()
      } else if (incoming) {
        restoreWorkspace()
        interrupt('phone')
      }
      state.call = { number, incoming, ringing: incoming, muted: false, elapsed: 0, resume: state.playing }
      state.playing = false
      state.digits = ''
      break
    }
    case 'answer': state.call.ringing = false; break
    case 'mute': state.call.muted = !state.call.muted; break
    case 'hangup':
      recentCalls.unshift([state.call.number, (state.call.ringing ? 'Missed' : state.call.incoming ? 'Incoming' : 'Outgoing') + ' · 7:42 PM'])
      recentCalls.pop()
      if (state.call.resume) state.playing = true
      state.call = null
      state.phoneTab = 'Recents'
      if (state.interruption?.id === 'phone') restoreWorkspace()
      break
    case 'filter': state.tab = Number(arg); break
    case 'media':
      if (!state.parked) return
      state.overlay = ''
      stopVideo()
      state.video = {id: Number(arg), elapsed: 0, playing: true, resume: state.playing}
      state.playing = false
      break
    case 'reveal':
      if (!state.video) state.dockRevealed = true
      syncControls(true)
      if (keyboard) $(state.video ? '[data-action="watch"]' : '#dock .active').focus({preventScroll: true})
      return
    case 'watch': {
      const cinema = $('.cinema')
      const video = $('video', cinema)
      const play = !state.video.playing
      state.video.playing = play
      cinema.classList.toggle('paused', !play)
      if (video) play ? video.play() : video.pause()
      const control = $('[data-action="watch"]', cinema)
      control.innerHTML = icon(play ? 'pause' : 'play', 40)
      control.ariaLabel = control.title = play ? 'Pause video' : 'Play video'
      syncControls(!play)
      if (keyboard && play) $('#reveal').focus({preventScroll: true})
      return
    }
    case 'end': stopVideo(); break
  }
  if (state.call && (state.playing || state.video)) state.call.resume = false
  if (['home', 'apps', 'open', 'prefer', 'side', 'swap', 'notify', 'hangup', 'reply', 'wall', 'save'].includes(type)) saveLayout()
  const update = () => {
    render(keyboard ? action : '')
    if (['directions', 'search', 'findContact', 'compose', 'number'].includes(type)) $('#overlay input').focus()
  }
  const movePanes = ['open', 'swap'].includes(type) || (!ambient && ['incoming', 'hangup'].includes(type))
  if (!fromVoice && movePanes && !state.home && display.classList.contains('show-apps') &&
      document.startViewTransition && !reduceMotion.matches) {
    document.startViewTransition(update)
  } else update()
}
setInterval(() => {
  if (state.call && !state.call.ringing) {
    state.call.elapsed++
    document.querySelectorAll('.call-time').forEach(t => t.textContent = duration(state.call.elapsed))
  }
  if (state.video?.playing) {
    const video = state.video
    if (++video.elapsed >= videos[video.id][3]) return act('end')
  } else if (state.playing && ++state.elapsed >= song()[3]) return act('next')
  progress()
}, 1000)

display.addEventListener('input', event => {
  const field = event.target
  if (field.id === 'entry') {
    overlay.querySelectorAll('.entry > button').forEach(item => item.hidden = !item.textContent.toLowerCase().includes(field.value.trim().toLowerCase()))
  } else if (field.type === 'search') {
    const results = [...overlay.querySelectorAll('.directions > button, .songs > button')]
    results.forEach(item => item.hidden = !item.textContent.toLowerCase().includes(field.value.trim().toLowerCase()))
    $('p', overlay).hidden = results.some(item => !item.hidden)
  } else if (field.dataset.seek) {
    const target = field.dataset.seek === 'video' ? state.video : state
    target.elapsed = Number(field.value)
    const clip = $('.cinema video')
    if (target === state.video && clip?.duration) clip.currentTime = target.elapsed % clip.duration
    progress()
  }
})
let gesture, dragged = false
function fit() {
  display.style.setProperty('--scale', Math.min(innerWidth / 1920, (innerHeight - (ambient ? reviewHeight() : 0)) / 768))
}
window.addEventListener('resize', fit)
function cancelGesture() {
  clearTimeout(gesture?.hold)
  gesture = null
}
window.addEventListener('blur', cancelGesture)
display.addEventListener('contextmenu', event => {
  if (gesture?.hold || event.target.closest('.wallpaper')) event.preventDefault()
})
display.addEventListener('pointerdown', event => {
  cancelGesture()
  if (!event.isPrimary) return
  dragged = false
  if (event.target.closest('input, #voice, #voice-toggle') || event.button !== 0) return
  const map = event.target.closest('.terrain')
  gesture = { x: event.clientX, y: event.clientY, map, dock: event.target.closest('#dock, #reveal'), pan: state.pan }
  const row = event.target.closest('.shortcuts, .reply-pills')
  if (row && event.pointerType === 'mouse') {
    gesture.row = row
    gesture.offset = row.scrollLeft
  }
  if (state.parked && event.target.closest('.wallpaper')) {
    gesture.hold = setTimeout(() => {
      dragged = true
      cancelGesture()
      act('background')
    }, 550)
  }
})
window.addEventListener('pointermove', event => {
  if (gesture?.hold && Math.hypot(event.clientX - gesture.x, event.clientY - gesture.y) > 12) {
    clearTimeout(gesture.hold)
    dragged = true
  }
  if (!event.isPrimary || !gesture) return
  if (gesture.row) {
    const dx = event.clientX - gesture.x
    if (Math.abs(dx) > 6 || dragged) {
      dragged = true
      gesture.row.scrollLeft = gesture.offset - dx / Number(display.style.getPropertyValue('--scale'))
    }
    return
  }
  if (!gesture.map) return
  const scale = display.getBoundingClientRect().width / 1920
  const dx = (event.clientX - gesture.x) / scale
  const dy = (event.clientY - gesture.y) / scale
  if (Math.hypot(dx, dy) < 12 && !dragged) return
  dragged = true
  const xLimit = 155
  state.pan = [Math.max(-xLimit, Math.min(xLimit, gesture.pan[0] + dx)), Math.max(-120, Math.min(120, gesture.pan[1] + dy))]
  gesture.map.style.translate = state.pan.map(n => n + 'px').join(' ')
})
window.addEventListener('pointercancel', cancelGesture)
window.addEventListener('pointerup', event => {
  if (!gesture || !event.isPrimary) return
  const {x, y, dock, map, row} = gesture
  cancelGesture()
  if (map || row?.matches('.reply-pills') || event.target.closest('.reply-pills')) return
  const dx = event.clientX - x, dy = event.clientY - y
  if (Math.max(Math.abs(dx), Math.abs(dy)) < Math.min(65, innerWidth * .085)) return
  dragged = true
  if (Math.abs(dy) > Math.abs(dx)) {
    if (dock?.id === 'reveal' && dy < 0 && !state.overlay) act('reveal')
    else if (dock && dy > 0 && (state.video || state.dockRevealed) && !state.overlay) {
      state.dockRevealed = false
      syncControls()
    }
    else if (dy > 0 && state.overlay) act('close')
  } else if (!dock && !state.overlay) act(dx < 0 ? 'apps' : 'home')
})
display.addEventListener('click', event => {
  if ((dragged && event.detail) || event.target.closest('#voice, #voice-toggle, #entry-form')) return
  const control = event.target.closest('button')
  if (control?.dataset.action === 'suggest') {
    const field = $('#media-search')
    field.value = control.ariaLabel
    field.dispatchEvent(new Event('input', { bubbles: true }))
  } else if (control?.dataset.action) act(control.dataset.action, !event.detail)
  else if (event.target === overlay) act('close')
  else if (event.target.closest('.cinema') && !event.target.closest('input')) syncControls(display.classList.contains('immersive'))
  else if (event.target.closest('.pane.resizable') && !event.target.closest('input')) {
    const side = Number(event.target.closest('.pane').dataset.side)
    act(side === state.large ? 'expand' : 'restore')
  }
})
document.addEventListener('keydown', event => {
  if (event.defaultPrevented) return
  if (event.key === 'Escape') {
    if (ambient && alertThread !== null) return act('hideAlert', true)
    act(state.overlay ? 'close' : state.video ? 'end' : !state.home && state.panes.includes('messages') && !state.list ? 'inbox' : 'home', true)
    return
  }
  if (event.target.matches('input') || event.metaKey || event.ctrlKey || event.altKey) return
  const key = event.key.toLowerCase()
  if (ambient && key === 'n') showAlert()
  if (key === 'i') act('incoming', !ambient)
  if (key === 'p') act('parking', true)
  if (state.overlay) return
  if (key === 'b' && state.home) act('background', true)
  if (key === 'arrowleft') act('home', true)
  if (key === 'arrowright') act('apps', true)
  if (key === 's' && !state.home) act('swap', true)
})
if (ambient) setupReview()
fit()
render()

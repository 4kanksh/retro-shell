// Colours from the app itself: background, lines, text, quiet text, accent.
const skins = {
  'ipod-charcoal': ['#000000', '#2b313c', '#c5c8d0', '#979ba7', '#8fb0e0'],
  'ipod-transparent-mod': ['#07182b', '#12365c', '#97cfff', '#6aa6dc', '#6db4ff'],
  'ipod-black-and-red': ['#12153a', '#401238', '#ff5a64', '#e8606c', '#ff5a64'],
  'ipod-blue-and-white': ['#0d2a5a', '#1d4d8c', '#f2f7ff', '#a9cdf2', '#4cc3ea'],
  'walkman-silver': ['#000000', '#33363b', '#e6e8ea', '#a4a8ae', '#e6e8ea'],
  'walkman-black': ['#000000', '#33363b', '#e6e8ea', '#a4a8ae', '#e6e8ea'],
  'cassette-light-cream': ['#e6e3d9', '#cbc8b9', '#1a2017', '#595b4f', '#1a2017'],
  'cassette-dark-sage': ['#1a2017', '#39432f', '#abb894', '#94a17e', '#abb894'],
  'cassette-black': ['#000000', '#444444', '#ffffff', '#b5b5b5', '#ffffff'],
  'radio-light-cream': ['#e6e3d9', '#cbc8b9', '#1a2017', '#595b4f', '#1a2017'],
  'radio-light-sage': ['#abb894', '#93a07c', '#1a2017', '#36402c', '#1a2017'],
  'radio-dark-navy': ['#1e2740', '#33405f', '#f3f5f9', '#a3b0cc', '#6b9df0'],
  'night-void': ['#000000', '#444444', '#ffffff', '#b5b5b5', '#ffffff'],
  'night-stars': ['#000000', '#444444', '#ffffff', '#b5b5b5', '#ffffff'],
  'terminal': ['#000000', '#0d4a29', '#1fe07a', '#19b563', '#1fe07a'],
  'crt': ['#000000', '#0d4a29', '#1fe07a', '#19b563', '#1fe07a'],
}
const phone = document.querySelector('.phone img')
const picker = document.querySelector('.picker')
const pause = document.querySelector('.pause')
let moving = !matchMedia('(prefers-reduced-motion: reduce)').matches

const still = (name) => `stills/${name}.webp`

// The small still picture shows at once. The moving one takes its place when it has loaded, unless another theme was chosen.
function show(name) {
  phone.dataset.name = name
  phone.src = still(name)
  if (!moving) return
  const preview = new Image()
  preview.onload = () => { if (moving && phone.dataset.name === name) phone.src = preview.src }
  preview.src = `previews/${name}.gif`
}

function wear(button) {
  const name = button.dataset.theme
  const [bg, soft, fg, quiet, accent] = skins[name]
  const page = document.documentElement.style
  Object.entries({ bg, soft, fg, quiet, accent, 'on-accent': bg }).forEach(([key, value]) => page.setProperty(`--${key}`, value))
  document.querySelector('meta[name=theme-color]').content = bg
  picker.querySelectorAll('button').forEach((other) => other.setAttribute('aria-pressed', other === button))
  show(name)
  phone.alt = `Preview of ${button.textContent}`
}

picker.addEventListener('click', (event) => {
  const button = event.target.closest('button')
  if (button) wear(button)
})
function label() {
  pause.textContent = moving ? 'Pause the preview' : 'Play the preview'
}
pause.addEventListener('click', () => { moving = !moving; label(); show(phone.dataset.name) })
if (!moving) { label(); show(phone.dataset.name) }

// All stills are loaded early, so choosing a theme never has to wait.
const ready = [...picker.children].map((button) => Object.assign(new Image(), { src: still(button.dataset.theme) }))

const STORAGE_KEY = 'medx-theme'
const listeners = new Set()

const read = () => {
  try { return localStorage.getItem(STORAGE_KEY) === 'dark' ? 'dark' : 'light' } catch { return 'light' }
}
let theme = read()

function apply(next) {
  theme = next
  document.documentElement.classList.toggle('dark', next === 'dark')
  listeners.forEach((notify) => notify())
}
apply(theme)

export const getTheme = () => theme
export const subscribe = (notify) => { listeners.add(notify); return () => listeners.delete(notify) }

export function setTheme(next) {
  try { localStorage.setItem(STORAGE_KEY, next) } catch { /* storage blocked */ }
  apply(next)
}

window.addEventListener('storage', (e) => { if (e.key === STORAGE_KEY) apply(read()) })

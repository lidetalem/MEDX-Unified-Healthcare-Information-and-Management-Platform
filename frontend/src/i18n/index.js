// English text is the translation key, so a missing entry falls back to readable English.
import am from './am'

const STORAGE_KEY = 'medx-lang'
const listeners = new Set()

const read = () => {
  try { return localStorage.getItem(STORAGE_KEY) === 'am' ? 'am' : 'en' } catch { return 'en' }
}
let lang = read()
document.documentElement.lang = lang

function apply(next) {
  lang = next
  document.documentElement.lang = next
  listeners.forEach((notify) => notify())
}

export const getLang = () => lang
export const subscribe = (notify) => { listeners.add(notify); return () => listeners.delete(notify) }

export function setLang(next) {
  try { localStorage.setItem(STORAGE_KEY, next) } catch { /* storage blocked */ }
  apply(next)
}

window.addEventListener('storage', (e) => { if (e.key === STORAGE_KEY) apply(read()) })

// Server messages that contain a changing part
const PATTERNS = [
  [/^Payment required before this service: (.+)$/, 'ከዚህ አገልግሎት በፊት ክፍያ ያስፈልጋል፦ {0}'],
  [/^(.+) not found$/, '{0} አልተገኘም'],
  [/^Not enough usable stock for (.+)$/, 'ለ{0} በቂ ጥቅም ላይ የሚውል ክምችት የለም'],
  [/^(.+) is already ordered for this consultation$/, '{0} ለዚህ ምክክር አስቀድሞ ታዟል'],
  [/^The amount is higher than the balance of (.+)$/, 'የገንዘብ መጠኑ ከቀሪው {0} ይበልጣል'],
]

function lookup(text) {
  if (Object.hasOwn(am, text)) return am[text]
  for (const [pattern, template] of PATTERNS) {
    const match = text.match(pattern)
    if (match) return template.replace('{0}', Object.hasOwn(am, match[1]) ? am[match[1]] : match[1])
  }
  return text
}

export function tr(text, params) {
  if (typeof text !== 'string') return text
  const out = lang === 'am' ? lookup(text) : text
  if (!params) return out
  return out.replace(/\{(\w+)\}/g, (whole, key) => (key in params ? params[key] ?? '' : whole))
}

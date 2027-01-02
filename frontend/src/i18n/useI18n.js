import { useSyncExternalStore } from 'react'
import { getLang, setLang, subscribe, tr } from './index'

/** Re-renders the calling component when the language changes, without remounting it. */
export function useI18n() {
  const lang = useSyncExternalStore(subscribe, getLang)
  return { lang, setLang, tr }
}

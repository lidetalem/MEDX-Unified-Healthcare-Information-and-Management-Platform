import { useSyncExternalStore } from 'react'
import { Moon, Sun } from 'lucide-react'
import { useI18n } from '../i18n/useI18n'
import { getTheme, setTheme, subscribe } from '../theme'

const LANGUAGES = [['en', 'EN', 'English'], ['am', 'አማ', 'አማርኛ']]

export default function Preferences({ floating }) {
  const { lang, setLang, tr } = useI18n()
  const theme = useSyncExternalStore(subscribe, getTheme)
  const dark = theme === 'dark'
  const themeLabel = tr(dark ? 'Switch to light mode' : 'Switch to dark mode')

  return (
    <div className={`flex items-center gap-1.5 ${floating ? 'absolute right-3 top-3 z-20' : ''}`}>
      <div role="group" aria-label={tr('Language')} className="flex rounded-lg border border-slate-300 bg-white p-0.5">
        {LANGUAGES.map(([code, short, name]) => (
          <button key={code} type="button" lang={code} title={name} aria-label={name} aria-pressed={lang === code}
            onClick={() => setLang(code)}
            className={`rounded-md px-2 py-1 text-xs font-semibold ${lang === code ? 'bg-blue-600 text-white' : 'text-slate-600 hover:bg-slate-100'}`}>
            {short}
          </button>
        ))}
      </div>
      <button type="button" onClick={() => setTheme(dark ? 'light' : 'dark')} title={themeLabel} aria-label={themeLabel}
        className="rounded-lg border border-slate-300 bg-white p-2 text-slate-700 hover:bg-slate-50">
        {dark ? <Sun size={16} /> : <Moon size={16} />}
      </button>
    </div>
  )
}

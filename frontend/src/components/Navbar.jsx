import { useI18n } from '../i18n/useI18n'
import { LogOut, Menu } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { ROLE_LABELS } from '../utils/roles'
import NotificationBell from './NotificationBell'
import Preferences from './Preferences'

export default function Navbar({ onMenu }) {
  const { tr } = useI18n()
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <header className="flex h-16 shrink-0 items-center justify-between border-b border-slate-200 bg-white px-4 lg:px-6">
      <div className="flex min-w-0 items-center gap-2">
        <button onClick={onMenu} aria-label={tr("Open menu")} className="rounded p-2 text-slate-600 hover:bg-slate-100 lg:hidden">
          <Menu size={20} />
        </button>
        <span className="truncate text-sm font-semibold text-slate-800">
          {user.institutionName || (user.role === 'PATIENT' ? tr('Patient portal') : tr('Platform Administration'))}
        </span>
      </div>
      <div className="flex shrink-0 items-center gap-1.5 sm:gap-3">
        <Preferences />
        <NotificationBell />
        <div className="hidden text-right sm:block">
          <p className="text-sm font-medium text-slate-800">{user.fullName}</p>
          <p className="text-xs text-slate-500">{tr(ROLE_LABELS[user.role]) || user.role}</p>
        </div>
        <button
          onClick={handleLogout}
          aria-label={tr('Logout')}
          className="inline-flex items-center gap-2 rounded-lg border border-slate-300 px-3 py-1.5 text-sm text-slate-700 hover:bg-slate-50"
        >
          <LogOut size={16} /> <span className="hidden md:inline">{tr('Logout')}</span>
        </button>
      </div>
    </header>
  )
}
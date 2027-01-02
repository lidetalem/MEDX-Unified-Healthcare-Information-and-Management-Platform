import { useI18n } from '../i18n/useI18n'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Bell } from 'lucide-react'
import api from '../api/axiosClient'
import { dateTime } from '../utils/format'

export default function NotificationBell() {
  const { tr } = useI18n()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [data, setData] = useState({ unreadCount: 0, items: [] })
  const box = useRef(null)

  const load = () => api.get('/notifications', { params: { size: 8 } }).then((r) => setData(r.data)).catch(() => {})

  // refresh every 30 seconds
  useEffect(() => {
    load()
    const t = setInterval(load, 30000)
    return () => clearInterval(t)
  }, [])

  useEffect(() => {
    const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false) }
    document.addEventListener('mousedown', close)
    return () => document.removeEventListener('mousedown', close)
  }, [])

  const click = async (n) => {
    setOpen(false)
    if (!n.read) { await api.post(`/notifications/${n.id}/read`).catch(() => {}); load() }
    if (n.link) navigate(n.link)
  }

  const readAll = async () => { await api.post('/notifications/read-all').catch(() => {}); load() }

  return (
    <div ref={box} className="relative">
      <button onClick={() => { setOpen(!open); if (!open) load() }}
        className="relative rounded-lg p-2 text-slate-600 hover:bg-slate-100" title={tr('Notifications')}>
        <Bell size={20} />
        {data.unreadCount > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-semibold text-white">
            {data.unreadCount > 9 ? '9+' : data.unreadCount}
          </span>
        )}
      </button>
      {open && (
        <div className="absolute right-0 z-50 mt-2 w-80 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-lg">
          <div className="flex items-center justify-between border-b border-slate-100 px-4 py-2">
            <span className="text-sm font-semibold text-slate-800">{tr('Notifications')}</span>
            {data.unreadCount > 0 && (
              <button onClick={readAll} className="text-xs text-blue-700 hover:underline">{tr('Mark all read')}</button>
            )}
          </div>
          <ul className="max-h-80 divide-y divide-slate-100 overflow-y-auto">
            {data.items.length === 0 && <li className="px-4 py-6 text-center text-sm text-slate-500">{tr('Nothing yet')}</li>}
            {data.items.map((n) => (
              <li key={n.id}>
                <button onClick={() => click(n)}
                  className={`block w-full px-4 py-3 text-left hover:bg-slate-50 ${n.read ? '' : 'bg-blue-50/60'}`}>
                  <span className="block text-sm font-medium text-slate-800">{n.title}</span>
                  <span className="mt-0.5 block text-xs text-slate-600">{n.message}</span>
                  <span className="mt-1 block text-[11px] text-slate-400">{dateTime(n.createdAt)}</span>
                </button>
              </li>
            ))}
          </ul>
          <Link to="/notifications" onClick={() => setOpen(false)}
            className="block border-t border-slate-100 px-4 py-2 text-center text-xs text-blue-700 hover:bg-slate-50">{tr('See all')}</Link>
        </div>
      )}
    </div>
  )
}

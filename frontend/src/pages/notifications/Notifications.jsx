import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api from '../../api/axiosClient'
import { dateTime } from '../../utils/format'
import { btnGhost } from '../../utils/styles'

export default function Notifications() {
  const { tr } = useI18n()
  const navigate = useNavigate()
  const [data, setData] = useState({ unreadCount: 0, items: [] })

  const load = () => api.get('/notifications', { params: { size: 50 } }).then((r) => setData(r.data)).catch(() => {})
  useEffect(() => { load() }, [])

  const open = async (n) => {
    if (!n.read) await api.post(`/notifications/${n.id}/read`).catch(() => {})
    if (n.link) navigate(n.link)
    else load()
  }
  const readAll = async () => { await api.post('/notifications/read-all').catch(() => {}); load() }

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Notifications')}</h1>
        {data.unreadCount > 0 && <button onClick={readAll} className={btnGhost}>{tr('Mark all read')}</button>}
      </div>
      <ul className="divide-y divide-slate-100 overflow-hidden rounded-2xl bg-white shadow-sm">
        {data.items.length === 0 && <li className="px-5 py-8 text-center text-sm text-slate-500">{tr('No notifications yet')}</li>}
        {data.items.map((n) => (
          <li key={n.id}>
            <button onClick={() => open(n)} className={`block w-full px-5 py-4 text-left hover:bg-slate-50 ${n.read ? '' : 'bg-blue-50/60'}`}>
              <span className="block text-sm font-medium text-slate-800">{n.title}</span>
              <span className="mt-0.5 block text-sm text-slate-600">{n.message}</span>
              <span className="mt-1 block text-xs text-slate-400">{dateTime(n.createdAt)}</span>
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
}

import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import api from '../../api/axiosClient'
import { getErrorMessage } from '../../utils/errors'
import { dateTime } from '../../utils/format'
import { inputClass, btnGhost } from '../../utils/styles'

const ACTIONS = [
  'LOGIN_FAILED', 'LOGIN_SUCCESS', 'ACCESS_REQUESTED', 'ACCESS_DECIDED', 'ACCESS_REVOKED', 'SHARED_RECORDS_VIEWED',
  'NETWORK_SEARCH', 'PATIENT_LINKED', 'PORTAL_ACTIVATED', 'REFERRAL', 'PAYMENT',
]

export default function AuditLog() {
  const { tr } = useI18n()
  const [action, setAction] = useState('')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [summary, setSummary] = useState(null)

  useEffect(() => { api.get('/audit/summary').then((r) => setSummary(r.data)).catch(() => {}) }, [])
  useEffect(() => {
    api.get('/audit', { params: { action: action || undefined, page, size: 25 } })
      .then((r) => setData(r.data)).catch((err) => toast.error(getErrorMessage(err)))
  }, [action, page])

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Security log')}</h1>
        <select value={action} onChange={(e) => { setAction(e.target.value); setPage(0) }} className={`${inputClass} max-w-[16rem]`}>
          <option value="">{tr('All events')}</option>
          {ACTIONS.map((a) => <option key={a} value={a}>{tr(a.replace(/_/g, ' ').toLowerCase())}</option>)}
        </select>
      </div>

      {summary && (
        <div className="grid gap-4 sm:grid-cols-3">
          {[['Events, last 24 hours', summary.eventsLast24h], ['Failed sign-ins, last 24 hours', summary.failedLoginsLast24h],
            ['Cross-hospital record views, last 24 hours', summary.accessEventsLast24h]].map(([l, v]) => (
            <div key={l} className="rounded-2xl bg-white p-5 shadow-sm">
              <p className="text-xs uppercase tracking-wide text-slate-500">{tr(l)}</p>
              <p className={`mt-1 text-2xl font-semibold ${l.startsWith('Failed') && v > 5 ? 'text-red-600' : 'text-slate-800'}`}>{v}</p>
            </div>
          ))}
        </div>
      )}

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr><th className="px-4 py-3">{tr('Time')}</th><th className="px-4 py-3">{tr('User')}</th><th className="px-4 py-3">{tr('Event')}</th><th className="px-4 py-3">{tr('Details')}</th><th className="px-4 py-3">{tr('IP')}</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {data.content.length === 0 && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">{tr('No events')}</td></tr>}
            {data.content.map((a) => (
              <tr key={a.id} className="hover:bg-slate-50">
                <td className="whitespace-nowrap px-4 py-2">{dateTime(a.createdAt)}</td>
                <td className="px-4 py-2">{a.username || '-'}<span className="block text-xs text-slate-500">{tr(a.role)}</span></td>
                <td className="px-4 py-2">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${a.action === 'LOGIN_FAILED' ? 'bg-red-100 text-red-700' : 'bg-slate-100 text-slate-700'}`}>{tr(a.action)}</span>
                </td>
                <td className="px-4 py-2 text-slate-600">{a.details}</td>
                <td className="px-4 py-2 font-mono text-xs text-slate-500">{a.ipAddress}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="flex items-center justify-between text-sm text-slate-600">
        <span>{tr('{totalElements} event', { totalElements: data.totalElements })}{data.totalElements === 1 ? '' : tr('s')}</span>
        <div className="flex items-center gap-2">
          <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}><ChevronLeft size={16} />{' '}{tr('Prev')}</button>
          <span>{tr('Page')}{' '}{data.totalPages === 0 ? 0 : page + 1}{' '}{tr('of {totalPages}', { totalPages: data.totalPages })}</span>
          <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>{tr('Next')}{' '}<ChevronRight size={16} /></button>
        </div>
      </div>
    </div>
  )
}

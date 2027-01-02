import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../../api/axiosClient'
import { ACCESS_STATUS, scopeLabel } from '../../utils/status'
import { dateTime } from '../../utils/format'

/** Every request this institution has sent to patients for records held elsewhere. */
export default function AccessRequests() {
  const { tr } = useI18n()
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    api.get('/network/access-requests').then((r) => setItems(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold text-slate-800">{tr('Access requests')}</h1>
      <p className="text-sm text-slate-500">{tr('Requests to read records created at other institutions, and what the patients answered. Start a new request from the patient page.')}</p>
      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr><th className="px-4 py-3">{tr('Patient')}</th><th className="px-4 py-3">{tr('Purpose')}</th><th className="px-4 py-3">{tr('Information')}</th><th className="px-4 py-3">{tr('Requested')}</th><th className="px-4 py-3">{tr('Status')}</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">{tr('Loading...')}</td></tr>}
            {!loading && items.length === 0 && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">{tr('No requests yet')}</td></tr>}
            {items.map((a) => (
              <tr key={a.id} className="hover:bg-slate-50">
                <td className="px-4 py-3">
                  {a.patientId ? <Link to={`/patients/${a.patientId}`} className="font-medium text-blue-700 hover:underline">{a.patientName}</Link> : a.patientName}
                  <span className="ml-2 font-mono text-xs text-slate-500">{a.patientMrn}</span>
                </td>
                <td className="px-4 py-3">{a.purpose}{a.source === 'REFERRAL' && <span className="ml-2 text-xs text-slate-500">{tr('(referral)')}</span>}</td>
                <td className="px-4 py-3 text-xs text-slate-600">{a.scopes.map(scopeLabel).join(', ')}</td>
                <td className="px-4 py-3 text-xs text-slate-600">{dateTime(a.requestedAt)}<span className="block">{tr('by {requestedByName}', { requestedByName: a.requestedByName })}</span></td>
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${ACCESS_STATUS[a.status].cls}`}>{tr(ACCESS_STATUS[a.status].label)}</span>
                  {a.status === 'APPROVED' && a.expiresAt && <span className="block text-xs text-slate-500">{tr('until {value}', { value: dateTime(a.expiresAt) })}</span>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}

import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Building2, ShieldCheck, Ticket } from 'lucide-react'
import api from '../../api/axiosClient'
import { QUEUE_STATUS } from '../../utils/status'

export default function PortalHome() {
  const { tr } = useI18n()
  const [profile, setProfile] = useState(null)
  const [tickets, setTickets] = useState([])
  const [requests, setRequests] = useState([])

  useEffect(() => {
    api.get('/me/profile').then((r) => setProfile(r.data)).catch(() => {})
    api.get('/me/queue').then((r) => setTickets(r.data)).catch(() => {})
    api.get('/me/access-requests').then((r) => setRequests(r.data)).catch(() => {})
  }, [])

  const pending = requests.filter((r) => r.status === 'PENDING')

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-2xl font-semibold text-slate-800">{tr('My health')}</h1>

      {profile && (
        <div className="rounded-2xl bg-white p-6 shadow-sm">
          <p className="text-xs uppercase tracking-wide text-slate-500">{tr('MedNexus Patient ID')}</p>
          <p className="mt-1 font-mono text-2xl font-semibold text-blue-700">{profile.globalId}</p>
          <p className="mt-3 text-lg font-medium text-slate-800">{profile.fullName}</p>
          <p className="text-sm text-slate-500">{tr('Born {dateOfBirth} - {phone}', { dateOfBirth: profile.dateOfBirth, phone: profile.phone })}</p>
          {profile.institutions.length > 0 && (
            <p className="mt-3 flex items-start gap-2 text-sm text-slate-600">
              <Building2 size={16} className="mt-0.5 shrink-0" />{' '}{tr('Registered at')}{' '}{profile.institutions.join(', ')}
            </p>
          )}
        </div>
      )}

      {pending.length > 0 && (
        <Link to="/my/access" className="flex items-center gap-3 rounded-2xl border border-amber-200 bg-amber-50 p-5 hover:bg-amber-100">
          <ShieldCheck className="text-amber-700" />
          <span className="text-sm text-amber-900">
            <span className="font-semibold">{tr('{length} request', { length: pending.length })}{pending.length === 1 ? '' : tr('s')}</span>{' '}{tr('to access your records are waiting for your answer.')}</span>
        </Link>
      )}

      <div className="rounded-2xl bg-white p-6 shadow-sm">
        <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-800"><Ticket size={16} />{' '}{tr('My queue today')}</h2>
        {tickets.length === 0 ? (
          <p className="mt-3 text-sm text-slate-500">{tr('You are not waiting for any doctor right now.')}</p>
        ) : (
          <ul className="mt-3 divide-y divide-slate-100 text-sm">
            {tickets.map((t) => (
              <li key={t.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                <span>
                  <span className="font-mono text-lg font-semibold text-slate-800">{t.ticket}</span>
                  <span className="ml-3 text-slate-700">{t.doctorName}</span>
                  <span className="block text-xs text-slate-500">{t.institutionName} - {t.departmentName}</span>
                </span>
                <span className="text-right">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${QUEUE_STATUS[t.status].cls}`}>{tr(QUEUE_STATUS[t.status].label)}</span>
                  {t.status === 'WAITING' && <span className="block text-xs text-slate-500">{tr('{ahead} patient', { ahead: t.ahead })}{t.ahead === 1 ? '' : tr('s')}{' '}{tr('ahead')}</span>}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        <Link to="/my/records" className="rounded-2xl bg-white p-5 shadow-sm hover:shadow">
          <p className="font-medium text-slate-800">{tr('My medical records')}</p>
          <p className="text-sm text-slate-500">{tr('Diagnoses, results, prescriptions and bills from every institution.')}</p>
        </Link>
        <Link to="/my/access" className="rounded-2xl bg-white p-5 shadow-sm hover:shadow">
          <p className="font-medium text-slate-800">{tr('Who can see my records')}</p>
          <p className="text-sm text-slate-500">{tr('Approve, reject or revoke access requests from hospitals.')}</p>
        </Link>
      </div>
    </div>
  )
}

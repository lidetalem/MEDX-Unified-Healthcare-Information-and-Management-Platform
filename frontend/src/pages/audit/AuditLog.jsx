import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import toast from 'react-hot-toast'
import { ChevronLeft, ChevronRight, Search, X } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import { getErrorMessage } from '../../utils/errors'
import { ROLE_LABELS } from '../../utils/roles'
import { ACTION_LABELS, ENTITY_LABELS, OUTCOME } from '../../utils/audit'
import { addDays, dateOf, timeOf, todayStr } from '../../utils/dates'
import { inputClass, btnGhost } from '../../utils/styles'

const PAGE_SIZE = 25

export default function AuditLog() {
  const { user } = useAuth()
  const [searchParams] = useSearchParams()
  const isSuper = user.role === 'SUPER_ADMIN'

  const [from, setFrom] = useState(addDays(todayStr(), -6))
  const [to, setTo] = useState(todayStr())
  const [action, setAction] = useState('')
  const [entityType, setEntityType] = useState('')
  const [outcome, setOutcome] = useState('')
  const [userQuery, setUserQuery] = useState('')
  const [debouncedUser, setDebouncedUser] = useState('')
  const [patientId, setPatientId] = useState(searchParams.get('patientId') || '')
  const [page, setPage] = useState(0)

  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [summary, setSummary] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const t = setTimeout(() => { setDebouncedUser(userQuery); setPage(0) }, 300)
    return () => clearTimeout(t)
  }, [userQuery])

  useEffect(() => {
    api.get('/audit/summary').then((r) => setSummary(r.data)).catch(() => {})
  }, [])

  useEffect(() => {
    setLoading(true)
    api.get('/audit/logs', {
      params: {
        from: from || undefined,
        to: to || undefined,
        action: action || undefined,
        entityType: entityType || undefined,
        outcome: outcome || undefined,
        username: debouncedUser || undefined,
        patientId: patientId || undefined,
        page,
        size: PAGE_SIZE,
      },
    })
      .then((res) => setData(res.data))
      .catch((err) => toast.error(getErrorMessage(err, 'Failed to load the audit log')))
      .finally(() => setLoading(false))
  }, [from, to, action, entityType, outcome, debouncedUser, patientId, page])

  const reset = (setter) => (e) => { setter(e.target.value); setPage(0) }

  const cards = summary && [
    { label: 'Events (24 h)', value: summary.events24h, warn: false },
    { label: 'Failed logins (24 h)', value: summary.failedLogins24h, warn: summary.failedLogins24h > 0 },
    { label: 'Denied attempts (24 h)', value: summary.denied24h, warn: summary.denied24h > 0 },
    { label: 'Patient record views (24 h)', value: summary.patientViews24h, warn: false },
  ]

  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-2xl font-semibold text-slate-800">Audit log</h1>
        <p className="mt-1 text-sm text-slate-500">
          A permanent record of who accessed or changed data. Entries cannot be edited or deleted.
        </p>
      </div>

      {cards && (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {cards.map((c) => (
            <div key={c.label} className={`rounded-2xl p-4 shadow-sm ${c.warn ? 'bg-amber-50' : 'bg-white'}`}>
              <p className="text-xs uppercase tracking-wide text-slate-500">{c.label}</p>
              <p className="mt-1 text-2xl font-semibold text-slate-800">{c.value}</p>
            </div>
          ))}
        </div>
      )}

      {/* Filters */}
      <div className="grid gap-3 rounded-2xl bg-white p-4 shadow-sm sm:grid-cols-2 lg:grid-cols-4">
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">From</label>
          <input type="date" value={from} max={to || undefined} onChange={reset(setFrom)} className={inputClass} />
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">To</label>
          <input type="date" value={to} min={from || undefined} onChange={reset(setTo)} className={inputClass} />
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">Action</label>
          <select value={action} onChange={reset(setAction)} className={inputClass}>
            <option value="">All actions</option>
            {Object.entries(ACTION_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">Target</label>
          <select value={entityType} onChange={reset(setEntityType)} className={inputClass}>
            <option value="">All targets</option>
            {Object.entries(ENTITY_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium text-slate-600">Outcome</label>
          <select value={outcome} onChange={reset(setOutcome)} className={inputClass}>
            <option value="">All outcomes</option>
            {Object.entries(OUTCOME).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}
          </select>
        </div>
        <div className="sm:col-span-1 lg:col-span-2">
          <label className="mb-1 block text-xs font-medium text-slate-600">User</label>
          <div className="relative">
            <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input value={userQuery} onChange={(e) => setUserQuery(e.target.value)}
              placeholder="Username" className={`${inputClass} pl-9`} />
          </div>
        </div>
        {patientId && (
          <div className="flex items-end">
            <button className={btnGhost} onClick={() => { setPatientId(''); setPage(0) }}>
              <X size={16} /> Patient #{patientId}
            </button>
          </div>
        )}
      </div>

      {/* Table */}
      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">Time</th>
              <th className="px-4 py-3">User</th>
              <th className="px-4 py-3">Action</th>
              <th className="px-4 py-3">Target</th>
              <th className="px-4 py-3">Patient</th>
              {isSuper && <th className="px-4 py-3">Institution</th>}
              <th className="px-4 py-3">Outcome</th>
              <th className="px-4 py-3">IP</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="8" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
            {!loading && data.content.length === 0 && (
              <tr><td colSpan="8" className="px-4 py-6 text-center text-slate-500">No entries found</td></tr>
            )}
            {!loading && data.content.map((e) => (
              <tr key={e.id} className="hover:bg-slate-50" title={`${e.httpMethod || ''} ${e.path || ''} (${e.statusCode ?? ''})`}>
                <td className="whitespace-nowrap px-4 py-3">
                  <span className="text-slate-800">{dateOf(e.createdAt)}</span>
                  <span className="ml-2 text-slate-500">{timeOf(e.createdAt)}</span>
                </td>
                <td className="px-4 py-3">
                  <span className="font-medium text-slate-800">{e.userFullName || e.username || '-'}</span>
                  <span className="block text-xs text-slate-500">
                    {e.userFullName && e.username ? `${e.username} · ` : ''}{ROLE_LABELS[e.role] || e.role || ''}
                  </span>
                </td>
                <td className="px-4 py-3">
                  {ACTION_LABELS[e.action] || e.action}
                  {e.details && <span className="block text-xs text-slate-500">{e.details}</span>}
                </td>
                <td className="px-4 py-3">
                  {ENTITY_LABELS[e.entityType] || e.entityType || '-'}
                  {e.entityId && e.entityType !== 'AUTH' && (
                    <span className="ml-1 text-xs text-slate-500">#{e.entityId}</span>
                  )}
                </td>
                <td className="px-4 py-3">
                  {e.patientId ? (
                    !isSuper && e.patientName ? (
                      <Link to={`/patients/${e.patientId}`} className="text-blue-700 hover:underline">
                        {e.patientName}
                        <span className="ml-1 font-mono text-xs text-slate-500">{e.patientMrn}</span>
                      </Link>
                    ) : <span className="text-xs text-slate-500">#{e.patientId}</span>
                  ) : '-'}
                </td>
                {isSuper && <td className="px-4 py-3">{e.institutionName || 'Platform'}</td>}
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${(OUTCOME[e.outcome] || OUTCOME.FAILED).cls}`}>
                    {(OUTCOME[e.outcome] || OUTCOME.FAILED).label}
                  </span>
                </td>
                <td className="whitespace-nowrap px-4 py-3 font-mono text-xs text-slate-500">{e.ipAddress || '-'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="flex items-center justify-between text-sm text-slate-600">
        <span>{data.totalElements} entr{data.totalElements === 1 ? 'y' : 'ies'}</span>
        <div className="flex items-center gap-2">
          <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}>
            <ChevronLeft size={16} /> Prev
          </button>
          <span>Page {data.totalPages === 0 ? 0 : page + 1} of {data.totalPages}</span>
          <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>
            Next <ChevronRight size={16} />
          </button>
        </div>
      </div>
    </div>
  )
}
import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Check, ShieldOff, X } from 'lucide-react'
import api from '../../api/axiosClient'
import { getErrorMessage } from '../../utils/errors'
import { ACCESS_STATUS, scopeLabel } from '../../utils/status'
import { dateTime } from '../../utils/format'
import { btnPrimary, btnGhost } from '../../utils/styles'

export default function PortalAccess() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)

  const load = () =>
    api.get('/me/access-requests').then((r) => setItems(r.data)).catch((err) => toast.error(getErrorMessage(err)))
      .finally(() => setLoading(false))
  useEffect(() => { load() }, [])

  const act = async (id, action, msg) => {
    if (action !== 'approve' && !window.confirm(action === 'reject' ? 'Reject this request?' : 'Revoke this access now?')) return
    try {
      await api.post(`/me/access-requests/${id}/${action}`)
      toast.success(msg)
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-2xl font-semibold text-slate-800">Who can see my records</h1>
      <p className="text-sm text-slate-500">
        An institution can read your records from other hospitals only after you approve, and only for the time it asked for.
      </p>
      {loading && <p className="text-sm text-slate-500">Loading...</p>}
      {!loading && items.length === 0 && <p className="rounded-2xl bg-white p-6 text-sm text-slate-500 shadow-sm">No requests yet.</p>}
      {items.map((r) => (
        <div key={r.id} className="rounded-2xl bg-white p-5 shadow-sm">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div>
              <p className="font-medium text-slate-800">{r.institutionName}</p>
              <p className="text-xs text-slate-500">Requested by {r.requestedByName} on {dateTime(r.requestedAt)}</p>
            </div>
            <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${ACCESS_STATUS[r.status].cls}`}>{ACCESS_STATUS[r.status].label}</span>
          </div>
          <p className="mt-2 text-sm text-slate-700">{r.purpose}</p>
          <p className="mt-1 text-xs text-slate-500">
            Wants: {r.scopes.map(scopeLabel).join(', ')} - for {r.durationHours >= 24 ? `${Math.round(r.durationHours / 24)} day(s)` : `${r.durationHours} hours`}
            {r.source === 'REFERRAL' ? ' - given through a referral' : ''}
          </p>
          {r.status === 'APPROVED' && r.expiresAt && <p className="mt-1 text-xs text-green-700">Access ends {dateTime(r.expiresAt)}</p>}
          <div className="mt-3 flex gap-2">
            {r.status === 'PENDING' && (
              <>
                <button onClick={() => act(r.id, 'approve', 'Access approved')} className={btnPrimary}><Check size={16} /> Approve</button>
                <button onClick={() => act(r.id, 'reject', 'Request rejected')} className={btnGhost}><X size={16} /> Reject</button>
              </>
            )}
            {r.status === 'APPROVED' && (
              <button onClick={() => act(r.id, 'revoke', 'Access revoked')} className={btnGhost}><ShieldOff size={16} /> Revoke access</button>
            )}
          </div>
        </div>
      ))}
    </div>
  )
}

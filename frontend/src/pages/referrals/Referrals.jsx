import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Check, CheckCheck, ChevronLeft, ChevronRight, X } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { REFERRAL_STATUS, scopeLabel } from '../../utils/status'
import { dateTime } from '../../utils/format'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

export default function Referrals() {
  const { tr } = useI18n()
  const { user } = useAuth()
  const [direction, setDirection] = useState('INCOMING')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [respond, setRespond] = useState(null) // { referral, action }
  const [note, setNote] = useState('')
  const [saving, setSaving] = useState(false)

  const load = async () => {
    setLoading(true)
    try {
      const { data } = await api.get('/referrals', { params: { direction, page, size: 15 } })
      setData(data)
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Failed to load referrals')))
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => { load() }, [direction, page])

  const canRespond = ['INSTITUTION_ADMIN', 'DOCTOR', 'RECEPTIONIST'].includes(user.role)
  const canComplete = ['INSTITUTION_ADMIN', 'DOCTOR'].includes(user.role)

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      await api.post(`/referrals/${respond.referral.id}/${respond.action}`, { note })
      toast.success(tr('Done'))
      setRespond(null)
      setNote('')
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  const cancel = async (r) => {
    if (!window.confirm(tr('Cancel this referral?'))) return
    try {
      await api.post(`/referrals/${r.id}/cancel`)
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Referrals')}</h1>
        <div className="flex gap-2 text-sm">
          {[['INCOMING', 'Received'], ['OUTGOING', 'Sent']].map(([v, l]) => (
            <button key={v} onClick={() => { setDirection(v); setPage(0) }}
              className={`rounded-lg px-3 py-1.5 ${direction === v ? 'bg-blue-600 text-white' : 'bg-white text-slate-700 shadow-sm'}`}>{tr(l)}</button>
          ))}
        </div>
      </div>

      <div className="space-y-3">
        {loading && <p className="text-sm text-slate-500">{tr('Loading...')}</p>}
        {!loading && data.content.length === 0 && <p className="rounded-2xl bg-white p-6 text-sm text-slate-500 shadow-sm">{tr('No referrals.')}</p>}
        {data.content.map((r) => (
          <div key={r.id} className="rounded-2xl bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div>
                <p className="font-medium text-slate-800">
                  {r.localPatientId ? <Link to={`/patients/${r.localPatientId}`} className="text-blue-700 hover:underline">{r.patientName}</Link> : r.patientName}
                  {r.urgency === 'URGENT' && <span className="ml-2 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">{tr('Urgent')}</span>}
                </p>
                <p className="text-xs text-slate-500">{tr('{fromInstitutionName} to {value}', { fromInstitutionName: r.fromInstitutionName, value: r.toDoctorName || r.toDepartmentName || r.toInstitutionName })}{r.specialty ? ` (${r.specialty})` : ''}{' '}{tr('- {value} - by {referredByName}', { value: dateTime(r.createdAt), referredByName: r.referredByName })}</p>
              </div>
              <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${REFERRAL_STATUS[r.status].cls}`}>{tr(REFERRAL_STATUS[r.status].label)}</span>
            </div>
            <p className="mt-2 text-sm text-slate-700">{r.reason}</p>
            {r.attachments.length > 0 && (
              <p className="mt-1 text-xs text-slate-500">{tr('Shared:')}{' '}{r.attachments.map(scopeLabel).join(', ')}</p>
            )}
            {r.responseNote && <p className="mt-1 text-xs text-slate-600">{tr('Answer from {respondedByName}: {responseNote}', { respondedByName: r.respondedByName, responseNote: r.responseNote })}</p>}

            <div className="mt-3 flex flex-wrap gap-2">
              {r.direction === 'INCOMING' && r.status === 'PENDING' && canRespond && (
                <>
                  <button onClick={() => { setRespond({ referral: r, action: 'accept' }); setNote('') }} className={btnPrimary}><Check size={16} />{' '}{tr('Accept')}</button>
                  <button onClick={() => { setRespond({ referral: r, action: 'reject' }); setNote('') }} className={btnGhost}><X size={16} />{' '}{tr('Reject')}</button>
                </>
              )}
              {r.direction === 'INCOMING' && r.status === 'ACCEPTED' && canComplete && (
                <button onClick={() => { setRespond({ referral: r, action: 'complete' }); setNote('') }} className={btnGhost}><CheckCheck size={16} />{' '}{tr('Mark completed')}</button>
              )}
              {r.direction === 'OUTGOING' && r.status === 'PENDING' && user.role === 'DOCTOR' && (
                <button onClick={() => cancel(r)} className={btnGhost}>{tr('Cancel referral')}</button>
              )}
            </div>
          </div>
        ))}
      </div>

      <div className="flex items-center justify-between text-sm text-slate-600">
        <span>{tr('{totalElements} referral', { totalElements: data.totalElements })}{data.totalElements === 1 ? '' : tr('s')}</span>
        <div className="flex items-center gap-2">
          <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}><ChevronLeft size={16} />{' '}{tr('Prev')}</button>
          <span>{tr('Page')}{' '}{data.totalPages === 0 ? 0 : page + 1}{' '}{tr('of {totalPages}', { totalPages: data.totalPages })}</span>
          <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>{tr('Next')}{' '}<ChevronRight size={16} /></button>
        </div>
      </div>

      <Modal open={!!respond} onClose={() => setRespond(null)}
        title={respond ? tr({ accept: 'Accept referral', reject: 'Reject referral', complete: 'Complete referral' }[respond.action]) : ''}>
        <form onSubmit={submit} className="space-y-4">
          {respond?.action === 'accept' && respond.referral.toInstitutionName !== respond.referral.fromInstitutionName && (
            <p className="rounded-lg bg-blue-50 p-3 text-xs text-blue-800">{tr('Accepting creates the patient record at your institution and gives you read access to the information the sender chose to share, for 30 days. The patient can revoke it at any time.')}</p>
          )}
          <div>
            <label className={labelClass}>{tr('Note')}</label>
            <textarea value={note} onChange={(e) => setNote(e.target.value)} rows={3} maxLength={300} className={inputClass} />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setRespond(null)} className={btnGhost}>{tr('Cancel')}</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{saving ? tr('Saving...') : tr('Confirm')}</button>
          </div>
        </form>
      </Modal>
    </div>
  )
}

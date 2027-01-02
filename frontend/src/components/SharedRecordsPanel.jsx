import { useI18n } from '../i18n/useI18n'
import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Globe2, Send } from 'lucide-react'
import api from '../api/axiosClient'
import { useAuth } from '../context/AuthContext'
import Modal from './Modal'
import RecordsView from './RecordsView'
import { getErrorMessage } from '../utils/errors'
import { ACCESS_REQUEST_ROLES, SHARED_RECORD_ROLES } from '../utils/roles'
import { ACCESS_SCOPES, ACCESS_STATUS, scopeLabel } from '../utils/status'
import { dateTime } from '../utils/format'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../utils/styles'

function RequestModal({ open, patientId, onClose, onSaved }) {
  const { tr } = useI18n()
  const [form, setForm] = useState({ purpose: '', scopes: ['DIAGNOSES', 'LAB_RESULTS', 'PRESCRIPTIONS'], durationHours: 24 })
  const [saving, setSaving] = useState(false)

  const toggle = (v) => setForm({ ...form, scopes: form.scopes.includes(v) ? form.scopes.filter((x) => x !== v) : [...form.scopes, v] })

  const submit = async (e) => {
    e.preventDefault()
    if (form.scopes.length === 0) { toast.error(tr('Select at least one type of information')); return }
    setSaving(true)
    try {
      await api.post('/network/access-requests', { patientId, ...form, durationHours: Number(form.durationHours) })
      toast.success(tr('Request sent to the patient'))
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={open} onClose={onClose} title={tr('Request access to records')}>
      <form onSubmit={submit} className="space-y-4">
        <p className="text-xs text-slate-500">{tr('The patient is notified and decides. Access is temporary and can be revoked by the patient.')}</p>
        <div>
          <label className={labelClass}>{tr('Purpose *')}</label>
          <input value={form.purpose} onChange={(e) => setForm({ ...form, purpose: e.target.value })} className={inputClass}
            placeholder={tr('e.g. Continue treatment of chronic condition')} maxLength={200} required />
        </div>
        <div>
          <p className={labelClass}>{tr('Information needed')}</p>
          <div className="space-y-1">
            {ACCESS_SCOPES.map((s) => (
              <label key={s.value} className="flex items-center gap-2 text-sm text-slate-700">
                <input type="checkbox" checked={form.scopes.includes(s.value)} onChange={() => toggle(s.value)} /> {tr(s.label)}
              </label>
            ))}
          </div>
        </div>
        <div>
          <label className={labelClass}>{tr('Access needed for')}</label>
          <select value={form.durationHours} onChange={(e) => setForm({ ...form, durationHours: e.target.value })} className={inputClass}>
            <option value={4}>{tr('4 hours')}</option>
            <option value={24}>{tr('24 hours')}</option>
            <option value={72}>{tr('3 days')}</option>
            <option value={168}>{tr('7 days')}</option>
            <option value={720}>{tr('30 days')}</option>
          </select>
        </div>
        <div className="flex justify-end gap-2">
          <button type="button" onClick={onClose} className={btnGhost}>{tr('Cancel')}</button>
          <button type="submit" disabled={saving} className={btnPrimary}><Send size={16} /> {saving ? tr('Sending...') : tr('Send request')}</button>
        </div>
      </form>
    </Modal>
  )
}

/** On the patient page: ask for and read records created at other institutions. */
export default function SharedRecordsPanel({ patientId }) {
  const { tr } = useI18n()
  const { user } = useAuth()
  const canRequest = ACCESS_REQUEST_ROLES.includes(user.role)
  const canRead = SHARED_RECORD_ROLES.includes(user.role)

  const [requests, setRequests] = useState([])
  const [modal, setModal] = useState(false)
  const [records, setRecords] = useState(null)
  const [loadingRecords, setLoadingRecords] = useState(false)

  const load = () =>
    api.get('/network/access-requests')
      .then((r) => setRequests(r.data.filter((x) => x.patientId === Number(patientId))))
      .catch(() => {})
  useEffect(() => { load() }, [patientId])

  const active = requests.find((r) => r.status === 'APPROVED')
  const pending = requests.find((r) => r.status === 'PENDING')

  const view = async () => {
    setLoadingRecords(true)
    try {
      const { data } = await api.get(`/network/patients/${patientId}/shared-records`)
      setRecords(data)
    } catch (err) {
      toast.error(getErrorMessage(err))
      load()
    } finally {
      setLoadingRecords(false)
    }
  }

  if (!canRequest && !canRead) return null

  return (
    <div className="rounded-2xl bg-white p-6 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-800"><Globe2 size={16} />{' '}{tr('Records from other institutions')}</h2>
        <div className="flex gap-2">
          {active && canRead && <button onClick={view} disabled={loadingRecords} className={btnPrimary}>{loadingRecords ? tr('Loading...') : tr('View records')}</button>}
          {canRequest && !pending && <button onClick={() => setModal(true)} className={btnGhost}><Send size={16} />{' '}{tr('Request access')}</button>}
        </div>
      </div>

      {requests.length === 0 ? (
        <p className="mt-3 text-sm text-slate-500">{tr('No requests yet. If this patient was treated elsewhere on the network, ask for their permission to see those records.')}</p>
      ) : (
        <ul className="mt-3 divide-y divide-slate-100 text-sm">
          {requests.slice(0, 4).map((r) => (
            <li key={r.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
              <span className="text-slate-800">{r.purpose}
                <span className="block text-xs text-slate-500">
                  {r.scopes.map(scopeLabel).join(', ')}{' '}{tr('- requested {value}', { value: dateTime(r.requestedAt) })}{r.status === 'APPROVED' && r.expiresAt ? tr(' - valid until {value}', { value: dateTime(r.expiresAt) }) : ''}
                </span>
              </span>
              <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${ACCESS_STATUS[r.status].cls}`}>{tr(ACCESS_STATUS[r.status].label)}</span>
            </li>
          ))}
        </ul>
      )}

      {records && (
        <div className="mt-5 border-t border-slate-100 pt-5">
          <p className="mb-4 rounded-lg bg-amber-50 p-3 text-xs text-amber-800">{tr('Shared by the patient for a limited time. Every view is logged. Do not copy this information elsewhere.')}</p>
          <RecordsView records={records} />
        </div>
      )}
      <RequestModal open={modal} patientId={Number(patientId)} onClose={() => setModal(false)} onSaved={load} />
    </div>
  )
}

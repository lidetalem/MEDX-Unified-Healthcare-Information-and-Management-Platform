import { useI18n } from '../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Send } from 'lucide-react'
import api from '../api/axiosClient'
import Modal from './Modal'
import { getErrorMessage } from '../utils/errors'
import { ACCESS_SCOPES, REFERRAL_STATUS } from '../utils/status'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../utils/styles'

const EMPTY = {
  target: 'EXTERNAL', toInstitutionId: '', toDepartmentId: '', toDoctorId: '', specialty: '',
  reason: '', urgency: 'ROUTINE', attachments: ['DIAGNOSES', 'LAB_RESULTS'],
}

function ReferralModal({ open, encounterId, onClose, onSaved }) {
  const { tr } = useI18n()
  const [form, setForm] = useState(EMPTY)
  const [institutions, setInstitutions] = useState([])
  const [departments, setDepartments] = useState([])
  const [doctors, setDoctors] = useState([])
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setForm(EMPTY)
    api.get('/referrals/institutions').then((r) => setInstitutions(r.data)).catch(() => {})
    api.get('/departments').then((r) => setDepartments(r.data)).catch(() => {})
  }, [open])

  useEffect(() => {
    if (!open || form.target !== 'INTERNAL') return
    api.get('/queue/doctors', { params: { departmentId: form.toDepartmentId || undefined } })
      .then((r) => setDoctors(r.data)).catch(() => setDoctors([]))
  }, [open, form.target, form.toDepartmentId])

  const toggleScope = (v) => setForm({
    ...form,
    attachments: form.attachments.includes(v) ? form.attachments.filter((x) => x !== v) : [...form.attachments, v],
  })

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      const external = form.target === 'EXTERNAL'
      await api.post('/referrals', {
        encounterId,
        toInstitutionId: external ? Number(form.toInstitutionId) : null,
        toDepartmentId: !external && form.toDepartmentId ? Number(form.toDepartmentId) : null,
        toDoctorId: !external && form.toDoctorId ? Number(form.toDoctorId) : null,
        specialty: form.specialty || null,
        reason: form.reason,
        urgency: form.urgency,
        attachments: external ? form.attachments : [],
      })
      toast.success(tr('Referral sent'))
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={open} onClose={onClose} title={tr('Refer patient')}>
      <form onSubmit={submit} className="space-y-4">
        <div className="flex gap-2 text-sm">
          {[['EXTERNAL', 'Another institution'], ['INTERNAL', 'Inside this institution']].map(([v, label]) => (
            <button key={v} type="button" onClick={() => setForm({ ...form, target: v })}
              className={`rounded-lg px-3 py-1.5 ${form.target === v ? 'bg-blue-600 text-white' : 'bg-slate-100 text-slate-700'}`}>
              {tr(label)}
            </button>
          ))}
        </div>

        {form.target === 'EXTERNAL' ? (
          <>
            <div>
              <label className={labelClass}>{tr('Institution *')}</label>
              <select value={form.toInstitutionId} onChange={(e) => setForm({ ...form, toInstitutionId: e.target.value })} className={inputClass} required>
                <option value="">{tr('Select institution')}</option>
                {institutions.map((i) => <option key={i.id} value={i.id}>{i.name}{i.city ? `, ${i.city}` : ''}</option>)}
              </select>
            </div>
            <div>
              <label className={labelClass}>{tr('Specialty')}</label>
              <input value={form.specialty} onChange={(e) => setForm({ ...form, specialty: e.target.value })} className={inputClass} maxLength={100} />
            </div>
            <div>
              <p className={labelClass}>{tr('Information the receiving institution may read (30 days)')}</p>
              <div className="space-y-1">
                {ACCESS_SCOPES.map((s) => (
                  <label key={s.value} className="flex items-center gap-2 text-sm text-slate-700">
                    <input type="checkbox" checked={form.attachments.includes(s.value)} onChange={() => toggleScope(s.value)} /> {tr(s.label)}
                  </label>
                ))}
              </div>
            </div>
          </>
        ) : (
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className={labelClass}>{tr('Department')}</label>
              <select value={form.toDepartmentId} onChange={(e) => setForm({ ...form, toDepartmentId: e.target.value, toDoctorId: '' })} className={inputClass}>
                <option value="">{tr('Any')}</option>
                {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </div>
            <div>
              <label className={labelClass}>{tr('Doctor')}</label>
              <select value={form.toDoctorId} onChange={(e) => setForm({ ...form, toDoctorId: e.target.value })} className={inputClass}>
                <option value="">{tr('Any')}</option>
                {doctors.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </div>
          </div>
        )}

        <div>
          <label className={labelClass}>{tr('Reason for referral *')}</label>
          <textarea value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} rows={3} maxLength={500} className={inputClass} required />
        </div>
        <div>
          <label className={labelClass}>{tr('Urgency')}</label>
          <select value={form.urgency} onChange={(e) => setForm({ ...form, urgency: e.target.value })} className={inputClass}>
            <option value="ROUTINE">{tr('Routine')}</option>
            <option value="URGENT">{tr('Urgent')}</option>
          </select>
        </div>
        <div className="flex justify-end gap-2">
          <button type="button" onClick={onClose} className={btnGhost}>{tr('Cancel')}</button>
          <button type="submit" disabled={saving} className={btnPrimary}>{saving ? tr('Sending...') : tr('Send referral')}</button>
        </div>
      </form>
    </Modal>
  )
}

export default function ReferralPanel({ encounterId, patientId, canRefer }) {
  const { tr } = useI18n()
  const [items, setItems] = useState([])
  const [modal, setModal] = useState(false)

  const load = () =>
    api.get('/referrals', { params: { patientId, direction: 'OUTGOING', size: 10 } })
      .then((r) => setItems(r.data.content.filter((x) => x.encounterId === encounterId))).catch(() => {})
  useEffect(() => { load() }, [encounterId])

  return (
    <div className="rounded-2xl bg-white p-6 shadow-sm">
      <div className="flex items-center justify-between">
        <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-800"><Send size={16} />{' '}{tr('Referrals')}</h2>
        {canRefer && <button onClick={() => setModal(true)} className={btnGhost}><Send size={16} />{' '}{tr('Refer patient')}</button>}
      </div>
      {items.length === 0 ? (
        <p className="mt-3 text-sm text-slate-500">{tr('No referrals from this consultation.')}</p>
      ) : (
        <ul className="mt-3 divide-y divide-slate-100 text-sm">
          {items.map((r) => (
            <li key={r.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
              <span className="text-slate-800">{tr('To {value}', { value: r.toDoctorName || r.toDepartmentName || r.toInstitutionName })}<span className="block text-xs text-slate-500">{r.reason}</span>
              </span>
              <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${REFERRAL_STATUS[r.status].cls}`}>{tr(REFERRAL_STATUS[r.status].label)}</span>
            </li>
          ))}
        </ul>
      )}
      <p className="mt-3 text-xs text-slate-400"><Link to="/referrals" className="hover:underline">{tr('All referrals')}</Link></p>
      <ReferralModal open={modal} encounterId={encounterId} onClose={() => setModal(false)} onSaved={load} />
    </div>
  )
}

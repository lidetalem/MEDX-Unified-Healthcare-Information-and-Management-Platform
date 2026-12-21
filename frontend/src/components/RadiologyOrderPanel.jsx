import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Ban, Plus, ScanLine } from 'lucide-react'
import api from '../api/axiosClient'
import Modal from './Modal'
import Attachments from './Attachments'
import { getErrorMessage } from '../utils/errors'
import { MODALITY, RADIOLOGY_STATUS } from '../utils/status'
import { dateTime } from '../utils/format'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../utils/styles'

function OrderModal({ open, encounterId, onClose, onSaved }) {
  const [exams, setExams] = useState([])
  const [form, setForm] = useState({ examId: '', bodyPart: '', clinicalReason: '', priority: 'ROUTINE' })
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setForm({ examId: '', bodyPart: '', clinicalReason: '', priority: 'ROUTINE' })
    api.get('/radiology/exams').then((r) => setExams(r.data)).catch(() => setExams([]))
  }, [open])

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      await api.post('/radiology/orders', { encounterId, ...form, examId: Number(form.examId) })
      toast.success('Imaging requested')
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={open} onClose={onClose} title="Request imaging">
      <form onSubmit={submit} className="space-y-4">
        <div>
          <label className={labelClass}>Examination *</label>
          <select value={form.examId} onChange={(e) => setForm({ ...form, examId: e.target.value })} className={inputClass} required>
            <option value="">Select examination</option>
            {exams.map((x) => <option key={x.id} value={x.id}>{MODALITY[x.modality]}: {x.name}</option>)}
          </select>
          {exams.length === 0 && <p className="mt-1 text-xs text-amber-700">The examination catalog is empty. Ask radiology or the administrator to add exams.</p>}
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className={labelClass}>Body part *</label>
            <input value={form.bodyPart} onChange={(e) => setForm({ ...form, bodyPart: e.target.value })} className={inputClass} maxLength={80} required />
          </div>
          <div>
            <label className={labelClass}>Priority</label>
            <select value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })} className={inputClass}>
              <option value="ROUTINE">Routine</option>
              <option value="URGENT">Urgent</option>
            </select>
          </div>
        </div>
        <div>
          <label className={labelClass}>Clinical reason *</label>
          <textarea value={form.clinicalReason} onChange={(e) => setForm({ ...form, clinicalReason: e.target.value })}
            rows={3} maxLength={300} className={inputClass} required />
        </div>
        <div className="flex justify-end gap-2">
          <button type="button" onClick={onClose} className={btnGhost}>Cancel</button>
          <button type="submit" disabled={saving} className={btnPrimary}>{saving ? 'Sending...' : 'Send request'}</button>
        </div>
      </form>
    </Modal>
  )
}

/** Imaging requests of one consultation, shown to the doctor. */
export default function RadiologyOrderPanel({ encounterId, canOrder }) {
  const [orders, setOrders] = useState([])
  const [modal, setModal] = useState(false)
  const [openId, setOpenId] = useState(null)

  const load = () =>
    api.get('/radiology/orders', { params: { encounterId, size: 50 } })
      .then((r) => setOrders(r.data.content)).catch(() => {})
  useEffect(() => { load() }, [encounterId])

  const cancel = async (o) => {
    if (!window.confirm(`Cancel ${o.examName}?`)) return
    try {
      await api.post(`/radiology/orders/${o.id}/cancel`, { reason: '' })
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="rounded-2xl bg-white p-6 shadow-sm">
      <div className="flex items-center justify-between">
        <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-800"><ScanLine size={16} /> Imaging</h2>
        {canOrder && <button onClick={() => setModal(true)} className={btnGhost}><Plus size={16} /> Request imaging</button>}
      </div>
      {orders.length === 0 ? (
        <p className="mt-3 text-sm text-slate-500">No imaging requested.</p>
      ) : (
        <ul className="mt-3 divide-y divide-slate-100 text-sm">
          {orders.map((o) => (
            <li key={o.id} className="py-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <button onClick={() => setOpenId(openId === o.id ? null : o.id)} className="text-left">
                  <span className="font-medium text-slate-800">{o.examName}</span>
                  <span className="ml-2 text-slate-500">{o.bodyPart}</span>
                  {o.priority === 'URGENT' && <span className="ml-2 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">Urgent</span>}
                </button>
                <span className="flex items-center gap-2">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${RADIOLOGY_STATUS[o.status].cls}`}>{RADIOLOGY_STATUS[o.status].label}</span>
                  {canOrder && (o.status === 'ORDERED' || o.status === 'SCHEDULED') && (
                    <button title="Cancel" onClick={() => cancel(o)} className="rounded p-1.5 text-red-600 hover:bg-red-50"><Ban size={15} /></button>
                  )}
                </span>
              </div>
              {o.scheduledAt && o.status === 'SCHEDULED' && <p className="mt-1 text-xs text-slate-500">Scheduled: {dateTime(o.scheduledAt)}</p>}
              {openId === o.id && (
                <div className="mt-3 space-y-3 rounded-lg bg-slate-50 p-3">
                  <p className="text-xs text-slate-600"><span className="font-medium">Reason:</span> {o.clinicalReason}</p>
                  {o.status === 'REPORTED' && (
                    <div className="space-y-1 text-sm">
                      <p className="text-slate-800"><span className="font-medium">Findings:</span> {o.findings}</p>
                      <p className="text-slate-800"><span className="font-medium">Impression:</span> {o.impression}</p>
                      <p className="text-xs text-slate-500">Reported by {o.reportedByName} on {dateTime(o.reportedAt)}</p>
                    </div>
                  )}
                  {(o.status === 'PERFORMED' || o.status === 'REPORTED') && (
                    <div><p className="mb-1 text-xs font-medium uppercase text-slate-500">Images</p>
                      <Attachments ownerType="RADIOLOGY_ORDER" ownerId={o.id} /></div>
                  )}
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
      <OrderModal open={modal} encounterId={encounterId} onClose={() => setModal(false)} onSaved={load} />
    </div>
  )
}

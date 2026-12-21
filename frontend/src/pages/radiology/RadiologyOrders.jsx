import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Ban, CalendarClock, CheckCheck, ChevronLeft, ChevronRight, ClipboardEdit, Eye } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import Attachments from '../../components/Attachments'
import { getErrorMessage } from '../../utils/errors'
import { MODALITY, RADIOLOGY_STATUS } from '../../utils/status'
import { dateTime } from '../../utils/format'
import { nowInput } from '../../utils/dates'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

const PAGE_SIZE = 15

function OrderModal({ state, onClose, onSaved }) {
  const { order, mode } = state
  const [scheduledAt, setScheduledAt] = useState(nowInput())
  const [notes, setNotes] = useState('')
  const [findings, setFindings] = useState('')
  const [impression, setImpression] = useState('')
  const [imageCount, setImageCount] = useState(0)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!order) return
    setScheduledAt(order.scheduledAt ? order.scheduledAt.slice(0, 16) : nowInput())
    setNotes(order.techniqueNotes || '')
    setFindings(order.findings || '')
    setImpression(order.impression || '')
  }, [order, mode])

  const send = async (path, body, okMsg) => {
    setSaving(true)
    try {
      await api.post(`/radiology/orders/${order.id}/${path}`, body)
      toast.success(okMsg)
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  if (!order) return null
  const titles = { schedule: 'Schedule examination', perform: 'Complete examination', report: 'Radiology report', view: 'Radiology report' }

  return (
    <Modal open onClose={onClose} title={titles[mode]} wide>
      <div className="mb-4 rounded-lg bg-slate-50 p-3 text-sm">
        <p className="font-medium text-slate-800">{order.examName} <span className="font-normal text-slate-500">({MODALITY[order.modality]}, {order.bodyPart})</span></p>
        <p className="text-slate-600">{order.patientName} <span className="font-mono text-xs text-slate-500">{order.patientMrn}</span></p>
        <p className="mt-1 text-xs text-slate-600">Reason: {order.clinicalReason}</p>
      </div>

      {mode === 'schedule' && (
        <form onSubmit={(e) => { e.preventDefault(); send('schedule', { scheduledAt: `${scheduledAt}:00` }, 'Examination scheduled') }} className="space-y-4">
          <div>
            <label className={labelClass}>Date and time *</label>
            <input type="datetime-local" value={scheduledAt} onChange={(e) => setScheduledAt(e.target.value)} className={inputClass} required />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={onClose} className={btnGhost}>Cancel</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{saving ? 'Saving...' : 'Schedule'}</button>
          </div>
        </form>
      )}

      {mode === 'perform' && (
        <form onSubmit={(e) => { e.preventDefault(); send('perform', { techniqueNotes: notes }, 'Examination completed') }} className="space-y-4">
          <div>
            <label className={labelClass}>Images *</label>
            <Attachments ownerType="RADIOLOGY_ORDER" ownerId={order.id} canUpload canDelete onChange={(f) => setImageCount(f.length)} />
          </div>
          <div>
            <label className={labelClass}>Technique notes</label>
            <textarea value={notes} onChange={(e) => setNotes(e.target.value)} rows={3} maxLength={500} className={inputClass} />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={onClose} className={btnGhost}>Cancel</button>
            <button type="submit" disabled={saving || imageCount === 0} className={btnPrimary}>
              {saving ? 'Saving...' : 'Send to radiologist'}
            </button>
          </div>
        </form>
      )}

      {mode === 'report' && (
        <form onSubmit={(e) => { e.preventDefault(); send('report', { findings, impression }, 'Report submitted') }} className="space-y-4">
          <div>
            <label className={labelClass}>Images</label>
            <Attachments ownerType="RADIOLOGY_ORDER" ownerId={order.id} />
          </div>
          {order.techniqueNotes && <p className="text-xs text-slate-600">Technique: {order.techniqueNotes}</p>}
          <div>
            <label className={labelClass}>Findings *</label>
            <textarea value={findings} onChange={(e) => setFindings(e.target.value)} rows={5} maxLength={3000} className={inputClass} required />
          </div>
          <div>
            <label className={labelClass}>Impression *</label>
            <textarea value={impression} onChange={(e) => setImpression(e.target.value)} rows={3} maxLength={1000} className={inputClass} required />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={onClose} className={btnGhost}>Cancel</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{saving ? 'Saving...' : 'Submit report'}</button>
          </div>
        </form>
      )}

      {mode === 'view' && (
        <div className="space-y-4 text-sm">
          <div><p className="text-xs font-medium uppercase text-slate-500">Images</p>
            <Attachments ownerType="RADIOLOGY_ORDER" ownerId={order.id} /></div>
          <div><p className="text-xs font-medium uppercase text-slate-500">Findings</p><p className="whitespace-pre-wrap text-slate-800">{order.findings}</p></div>
          <div><p className="text-xs font-medium uppercase text-slate-500">Impression</p><p className="whitespace-pre-wrap text-slate-800">{order.impression}</p></div>
          <p className="text-xs text-slate-500">Reported by {order.reportedByName} on {dateTime(order.reportedAt)}</p>
          <div className="flex justify-end"><button onClick={onClose} className={btnGhost}>Close</button></div>
        </div>
      )}
    </Modal>
  )
}

export default function RadiologyOrders() {
  const { user } = useAuth()
  const isTech = user.role === 'RADIOLOGY_TECHNICIAN'
  const isRadiologist = user.role === 'RADIOLOGIST'

  const [filter, setFilter] = useState('PENDING')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [modal, setModal] = useState({ order: null, mode: 'view' })

  const load = async () => {
    setLoading(true)
    try {
      const params = { page, size: PAGE_SIZE }
      if (filter === 'PENDING') params.pending = true
      else if (filter) params.status = filter
      const { data } = await api.get('/radiology/orders', { params })
      setData(data)
    } catch (err) {
      toast.error(getErrorMessage(err, 'Failed to load imaging orders'))
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => { load() }, [filter, page])

  const cancel = async (o) => {
    if (!window.confirm(`Cancel ${o.examName} for ${o.patientName}?`)) return
    try {
      await api.post(`/radiology/orders/${o.id}/cancel`, { reason: '' })
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  const open = (order, mode) => setModal({ order, mode })

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">Radiology</h1>
        <select value={filter} onChange={(e) => { setFilter(e.target.value); setPage(0) }} className={`${inputClass} max-w-[12rem]`}>
          <option value="PENDING">Pending</option>
          <option value="REPORTED">Reported</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="">All</option>
        </select>
      </div>

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">Ordered</th><th className="px-4 py-3">Patient</th>
              <th className="px-4 py-3">Examination</th><th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
            {!loading && data.content.length === 0 && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">No imaging orders found</td></tr>}
            {!loading && data.content.map((o) => (
              <tr key={o.id} className="hover:bg-slate-50">
                <td className="whitespace-nowrap px-4 py-3">
                  <span className="text-slate-800">{dateTime(o.orderedAt)}</span>
                  <span className="block text-xs text-slate-500">by {o.orderedByName}</span>
                </td>
                <td className="px-4 py-3">
                  <Link to={`/patients/${o.patientId}`} className="font-medium text-blue-700 hover:underline">{o.patientName}</Link>
                  <span className="ml-2 font-mono text-xs text-slate-500">{o.patientMrn}</span>
                </td>
                <td className="px-4 py-3">
                  <span className="font-medium text-slate-800">{o.examName}</span>
                  <span className="ml-2 text-slate-500">{o.bodyPart}</span>
                  {o.priority === 'URGENT' && <span className="ml-2 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">Urgent</span>}
                  <span className="block text-xs text-slate-500">{o.clinicalReason}</span>
                </td>
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${RADIOLOGY_STATUS[o.status].cls}`}>{RADIOLOGY_STATUS[o.status].label}</span>
                  {o.scheduledAt && o.status === 'SCHEDULED' && <span className="block text-xs text-slate-500">{dateTime(o.scheduledAt)}</span>}
                </td>
                <td className="px-4 py-3">
                  <div className="flex justify-end gap-1">
                    {isTech && (o.status === 'ORDERED' || o.status === 'SCHEDULED') && (
                      <>
                        <button title="Schedule" onClick={() => open(o, 'schedule')} className="rounded p-2 text-slate-600 hover:bg-slate-100"><CalendarClock size={16} /></button>
                        <button title="Complete examination" onClick={() => open(o, 'perform')} className="rounded p-2 text-blue-700 hover:bg-blue-50"><CheckCheck size={16} /></button>
                      </>
                    )}
                    {isRadiologist && o.status === 'PERFORMED' && (
                      <button title="Write report" onClick={() => open(o, 'report')} className="rounded p-2 text-blue-700 hover:bg-blue-50"><ClipboardEdit size={16} /></button>
                    )}
                    {o.status === 'REPORTED' && (
                      <button title="View report" onClick={() => open(o, 'view')} className="rounded p-2 text-slate-600 hover:bg-slate-100"><Eye size={16} /></button>
                    )}
                    {(isTech || isRadiologist || (user.role === 'DOCTOR' && o.orderedById === user.id)) &&
                      (o.status === 'ORDERED' || o.status === 'SCHEDULED') && (
                      <button title="Cancel" onClick={() => cancel(o)} className="rounded p-2 text-red-600 hover:bg-red-50"><Ban size={16} /></button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="flex items-center justify-between text-sm text-slate-600">
        <span>{data.totalElements} order{data.totalElements === 1 ? '' : 's'}</span>
        <div className="flex items-center gap-2">
          <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}><ChevronLeft size={16} /> Prev</button>
          <span>Page {data.totalPages === 0 ? 0 : page + 1} of {data.totalPages}</span>
          <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next <ChevronRight size={16} /></button>
        </div>
      </div>

      <OrderModal state={modal} onClose={() => setModal({ order: null, mode: 'view' })} onSaved={load} />
    </div>
  )
}

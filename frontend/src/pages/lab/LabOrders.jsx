import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Ban, ChevronLeft, ChevronRight, ClipboardCheck, Droplet, Eye } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import LabResultModal from './LabResultModal'
import { getErrorMessage } from '../../utils/errors'
import { FLAG, ORDER_STATUS, formatResult } from '../../utils/lab'
import { dateOf, timeOf } from '../../utils/dates'
import { inputClass, btnGhost } from '../../utils/styles'
import PaymentStatus, { useCharges } from '../../components/PaymentStatus'

const PAGE_SIZE = 15

export default function LabOrders() {
  const { tr } = useI18n()
  const { user } = useAuth()
  const isTech = user.role === 'LAB_TECHNICIAN'
  const canCollect = isTech || user.role === 'NURSE'

  const [filter, setFilter] = useState('PENDING')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [resultModal, setResultModal] = useState({ order: null, mode: 'enter' })
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelReason, setCancelReason] = useState('')
  const [saving, setSaving] = useState(false)

  const load = async () => {
    setLoading(true)
    try {
      const params = { page, size: PAGE_SIZE }
      if (filter === 'PENDING') params.pending = true
      else if (filter) params.status = filter
      const { data } = await api.get('/lab/orders', { params })
      setData(data)
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Failed to load lab orders')))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [filter, page])
  const [charges, reloadCharges] = useCharges('LAB_ORDER', data.content.map((o) => o.id))

  const collect = async (o) => {
    try {
      await api.post(`/lab/orders/${o.id}/collect`)
      toast.success(tr('Sample marked as collected'))
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  const cancel = async () => {
    setSaving(true)
    try {
      await api.post(`/lab/orders/${cancelTarget.id}/cancel`, { reason: cancelReason })
      toast.success(tr('Order cancelled'))
      setCancelTarget(null)
      setCancelReason('')
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Laboratory')}</h1>
        <select value={filter} onChange={(e) => { setFilter(e.target.value); setPage(0) }}
          className={`${inputClass} max-w-[12rem]`}>
          <option value="PENDING">{tr('Pending')}</option>
          <option value="COMPLETED">{tr('Completed')}</option>
          <option value="CANCELLED">{tr('Cancelled')}</option>
          <option value="">{tr('All')}</option>
        </select>
      </div>

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">{tr('Ordered')}</th>
              <th className="px-4 py-3">{tr('Patient')}</th>
              <th className="px-4 py-3">{tr('Test')}</th>
              <th className="px-4 py-3">{tr('Result')}</th>
              <th className="px-4 py-3">{tr('Status')}</th>
              <th className="px-4 py-3 text-right">{tr('Actions')}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('Loading...')}</td></tr>}
            {!loading && data.content.length === 0 && (
              <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('No lab orders found')}</td></tr>
            )}
            {!loading && data.content.map((o) => {
              const pending = o.status === 'ORDERED' || o.status === 'SAMPLE_COLLECTED'
              const canCancel = pending && (isTech || (user.role === 'DOCTOR' && o.orderedById === user.id))
              return (
                <tr key={o.id} className="hover:bg-slate-50">
                  <td className="whitespace-nowrap px-4 py-3">
                    <span className="text-slate-800">{dateOf(o.orderedAt)} {timeOf(o.orderedAt)}</span>
                    <span className="block text-xs text-slate-500">{tr('by {orderedByName}', { orderedByName: o.orderedByName })}</span>
                  </td>
                  <td className="px-4 py-3">
                    <Link to={`/patients/${o.patientId}`} className="font-medium text-blue-700 hover:underline">
                      {o.patientName}
                    </Link>
                    <span className="ml-2 font-mono text-xs text-slate-500">{o.patientMrn}</span>
                  </td>
                  <td className="px-4 py-3">
                    <span className="font-medium text-slate-800">{o.testName}</span>
                    {o.priority === 'URGENT' && (
                      <span className="ml-2 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">{tr('Urgent')}</span>
                    )}
                    {o.clinicalNote && <span className="block text-xs text-slate-500">{o.clinicalNote}</span>}
                  </td>
                  <td className="px-4 py-3">
                    {o.result ? (
                      <span className="flex items-center gap-2">
                        {formatResult(o.result)}
                        {o.result.flag && (
                          <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${FLAG[o.result.flag].cls}`}>
                            {tr(FLAG[o.result.flag].label)}
                          </span>
                        )}
                      </span>
                    ) : '-'}
                  </td>
                  <td className="px-4 py-3">
                    <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${ORDER_STATUS[o.status].cls}`}>
                      {tr(ORDER_STATUS[o.status].label)}
                    </span>
                    <span className="mt-1 block"><PaymentStatus charge={charges[o.id]} onChanged={reloadCharges} /></span>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex justify-end gap-1">
                      {canCollect && o.status === 'ORDERED' && (
                        <button title={tr('Mark sample collected')} className="rounded p-2 text-slate-600 hover:bg-slate-100"
                          onClick={() => collect(o)}>
                          <Droplet size={16} />
                        </button>
                      )}
                      {isTech && pending && (
                        <button title={tr('Enter result')} className="rounded p-2 text-blue-700 hover:bg-blue-50"
                          onClick={() => setResultModal({ order: o, mode: 'enter' })}>
                          <ClipboardCheck size={16} />
                        </button>
                      )}
                      {o.status === 'COMPLETED' && (
                        <button title={tr('View result')} className="rounded p-2 text-slate-600 hover:bg-slate-100"
                          onClick={() => setResultModal({ order: o, mode: 'view' })}>
                          <Eye size={16} />
                        </button>
                      )}
                      {canCancel && (
                        <button title={tr('Cancel order')} className="rounded p-2 text-red-600 hover:bg-red-50"
                          onClick={() => { setCancelTarget(o); setCancelReason('') }}>
                          <Ban size={16} />
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>

      <div className="flex items-center justify-between text-sm text-slate-600">
        <span>{tr('{totalElements} order', { totalElements: data.totalElements })}{data.totalElements === 1 ? '' : tr('s')}</span>
        <div className="flex items-center gap-2">
          <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}>
            <ChevronLeft size={16} />{' '}{tr('Prev')}</button>
          <span>{tr('Page')}{' '}{data.totalPages === 0 ? 0 : page + 1}{' '}{tr('of {totalPages}', { totalPages: data.totalPages })}</span>
          <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>{tr('Next')}{' '}<ChevronRight size={16} />
          </button>
        </div>
      </div>

      <LabResultModal
        order={resultModal.order}
        mode={resultModal.mode}
        onClose={() => setResultModal({ order: null, mode: 'enter' })}
        onSaved={load}
      />

      <Modal open={!!cancelTarget} onClose={() => setCancelTarget(null)} title={tr('Cancel lab order')}>
        <p className="text-sm text-slate-600">{tr('Cancel')}{' '}<span className="font-medium">{cancelTarget?.testName}</span>{' '}{tr('for')}{' '}<span className="font-medium">{cancelTarget?.patientName}</span>?
        </p>
        <textarea value={cancelReason} onChange={(e) => setCancelReason(e.target.value)}
          maxLength={200} rows={3} placeholder={tr('Reason (optional)')} className={`${inputClass} mt-3`} />
        <div className="mt-4 flex justify-end gap-2">
          <button className={btnGhost} onClick={() => setCancelTarget(null)}>{tr('Keep order')}</button>
          <button disabled={saving} onClick={cancel}
            className="inline-flex items-center gap-2 rounded-lg bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700 disabled:opacity-60">
            {saving ? tr('Cancelling...') : tr('Cancel order')}
          </button>
        </div>
      </Modal>
    </div>
  )
}
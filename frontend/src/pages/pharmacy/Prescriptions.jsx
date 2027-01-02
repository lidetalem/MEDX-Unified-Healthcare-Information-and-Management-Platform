import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Ban, ChevronLeft, ChevronRight, Eye, PackageCheck } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import PrescriptionModal from './PrescriptionModal'
import { getErrorMessage } from '../../utils/errors'
import { RX_STATUS } from '../../utils/pharmacy'
import { dateOf, timeOf } from '../../utils/dates'
import { inputClass, btnGhost } from '../../utils/styles'

const PAGE_SIZE = 15

export default function Prescriptions() {
  const { tr } = useI18n()
  const { user } = useAuth()
  const isPharmacist = user.role === 'PHARMACIST'

  const [filter, setFilter] = useState('PENDING')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [selected, setSelected] = useState(null)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelReason, setCancelReason] = useState('')
  const [saving, setSaving] = useState(false)

  const load = async () => {
    setLoading(true)
    try {
      const params = { page, size: PAGE_SIZE }
      if (filter === 'PENDING') params.pending = true
      else if (filter) params.status = filter
      const { data } = await api.get('/prescriptions', { params })
      setData(data)
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Failed to load prescriptions')))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [filter, page])

  const cancel = async () => {
    setSaving(true)
    try {
      await api.post(`/prescriptions/${cancelTarget.id}/cancel`, { reason: cancelReason })
      toast.success(tr('Prescription cancelled'))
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
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Pharmacy')}</h1>
        <select value={filter} onChange={(e) => { setFilter(e.target.value); setPage(0) }}
          className={`${inputClass} max-w-[12rem]`}>
          <option value="PENDING">{tr('Open (to dispense)')}</option>
          <option value="DISPENSED">{tr('Dispensed')}</option>
          <option value="CANCELLED">{tr('Cancelled')}</option>
          <option value="">{tr('All')}</option>
        </select>
      </div>

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">{tr('Prescribed')}</th>
              <th className="px-4 py-3">{tr('Patient')}</th>
              <th className="px-4 py-3">{tr('Medicines')}</th>
              <th className="px-4 py-3">{tr('Doctor')}</th>
              <th className="px-4 py-3">{tr('Status')}</th>
              <th className="px-4 py-3 text-right">{tr('Actions')}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('Loading...')}</td></tr>}
            {!loading && data.content.length === 0 && (
              <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('No prescriptions found')}</td></tr>
            )}
            {!loading && data.content.map((r) => {
              const open = r.status === 'PENDING' || r.status === 'PARTIALLY_DISPENSED'
              const canCancel = open && (isPharmacist
                || (user.role === 'DOCTOR' && r.doctorId === user.id && r.status === 'PENDING'))
              return (
                <tr key={r.id} className="hover:bg-slate-50">
                  <td className="whitespace-nowrap px-4 py-3">{dateOf(r.prescribedAt)} {timeOf(r.prescribedAt)}</td>
                  <td className="px-4 py-3">
                    <Link to={`/patients/${r.patientId}`} className="font-medium text-blue-700 hover:underline">
                      {r.patientName}
                    </Link>
                    <span className="ml-2 font-mono text-xs text-slate-500">{r.patientMrn}</span>
                  </td>
                  <td className="max-w-[18rem] truncate px-4 py-3 text-slate-600"
                    title={r.items.map((i) => i.medicationName).join(', ')}>
                    {r.items.length} · {r.items.map((i) => i.medicationName).join(', ')}
                  </td>
                  <td className="px-4 py-3">{r.doctorName}</td>
                  <td className="px-4 py-3">
                    <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${RX_STATUS[r.status].cls}`}>
                      {tr(RX_STATUS[r.status].label)}
                    </span>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex justify-end gap-1">
                      {isPharmacist && open ? (
                        <button title={tr('Dispense')} className="rounded p-2 text-blue-700 hover:bg-blue-50"
                          onClick={() => setSelected(r)}>
                          <PackageCheck size={16} />
                        </button>
                      ) : (
                        <button title={tr('View')} className="rounded p-2 text-slate-600 hover:bg-slate-100"
                          onClick={() => setSelected(r)}>
                          <Eye size={16} />
                        </button>
                      )}
                      {canCancel && (
                        <button title={tr('Cancel prescription')} className="rounded p-2 text-red-600 hover:bg-red-50"
                          onClick={() => { setCancelTarget(r); setCancelReason('') }}>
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
        <span>{tr('{totalElements} prescription', { totalElements: data.totalElements })}{data.totalElements === 1 ? '' : tr('s')}</span>
        <div className="flex items-center gap-2">
          <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}>
            <ChevronLeft size={16} />{' '}{tr('Prev')}</button>
          <span>{tr('Page')}{' '}{data.totalPages === 0 ? 0 : page + 1}{' '}{tr('of {totalPages}', { totalPages: data.totalPages })}</span>
          <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>{tr('Next')}{' '}<ChevronRight size={16} />
          </button>
        </div>
      </div>

      <PrescriptionModal rx={selected} onClose={() => setSelected(null)} onChanged={load} />

      <Modal open={!!cancelTarget} onClose={() => setCancelTarget(null)} title={tr('Cancel prescription')}>
        <p className="text-sm text-slate-600">{tr('Cancel the prescription of')}{' '}<span className="font-medium">{cancelTarget?.patientName}</span>?
          {cancelTarget?.status === 'PARTIALLY_DISPENSED' && tr(' Medicines already dispensed stay recorded.')}
        </p>
        <textarea value={cancelReason} onChange={(e) => setCancelReason(e.target.value)}
          maxLength={200} rows={3} placeholder={tr('Reason (optional)')} className={`${inputClass} mt-3`} />
        <div className="mt-4 flex justify-end gap-2">
          <button className={btnGhost} onClick={() => setCancelTarget(null)}>{tr('Keep')}</button>
          <button disabled={saving} onClick={cancel}
            className="inline-flex items-center gap-2 rounded-lg bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700 disabled:opacity-60">
            {saving ? tr('Cancelling...') : tr('Cancel prescription')}
          </button>
        </div>
      </Modal>
    </div>
  )
}
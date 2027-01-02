import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import api from '../../api/axiosClient'
import Modal from '../../components/Modal'
import Attachments from '../../components/Attachments'
import { useAuth } from '../../context/AuthContext'
import { getErrorMessage } from '../../utils/errors'
import { FLAG, formatResult } from '../../utils/lab'
import { dateOf, timeOf } from '../../utils/dates'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

export default function LabResultModal({ order, mode, onClose, onSaved }) {
  const { tr } = useI18n()
  const { user } = useAuth()
  const isTech = user.role === 'LAB_TECHNICIAN'
  const [value, setValue] = useState('')
  const [flag, setFlag] = useState('')
  const [comments, setComments] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    setValue('')
    setFlag('')
    setComments('')
  }, [order])

  if (!order) return null
  const isText = order.resultType === 'TEXT'
  const r = order.result

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      await api.post(`/lab/orders/${order.id}/result`, { value, flag: flag || null, comments })
      toast.success(tr('Result saved'))
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={!!order} onClose={onClose} title={`${order.testName}: ${order.patientName || ''}`}>
      {mode === 'view' && r ? (
        <div className="space-y-4 text-sm">
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">{tr('Result')}</p>
            <p className="mt-1 flex items-center gap-2 text-lg font-semibold text-slate-800">
              {formatResult(r)}
              {r.flag && (
                <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${FLAG[r.flag].cls}`}>
                  {tr(FLAG[r.flag].label)}
                </span>
              )}
            </p>
          </div>
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">{tr('Reference range')}</p>
            <p className="mt-1 text-slate-800">{r.referenceRange || '-'}{r.referenceRange && r.unit ? ` ${r.unit}` : ''}</p>
          </div>
          {r.comments && (
            <div>
              <p className="text-xs uppercase tracking-wide text-slate-500">{tr('Comments')}</p>
              <p className="mt-1 whitespace-pre-wrap text-slate-800">{r.comments}</p>
            </div>
          )}
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">{tr('Supporting reports')}</p>
            <div className="mt-1"><Attachments ownerType="LAB_ORDER" ownerId={order.id} canUpload={isTech} canDelete={isTech} /></div>
          </div>
          <p className="text-xs text-slate-500">{tr('Entered by {technicianName} on {value} {value2}', { technicianName: r.technicianName, value: dateOf(r.resultedAt), value2: timeOf(r.resultedAt) })}</p>
          <div className="flex justify-end">
            <button className={btnGhost} onClick={onClose}>{tr('Close')}</button>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="rounded-lg bg-slate-50 p-3 text-xs text-slate-600">
            {order.referenceRange
              ? <>{tr('Reference range:')}{' '}<span className="font-medium text-slate-800">
                  {order.referenceRange}{order.unit ? ` ${order.unit}` : ''}</span></>
              : tr('No reference range defined.')}
            {order.clinicalNote && <p className="mt-1">{tr('Clinical note: {clinicalNote}', { clinicalNote: order.clinicalNote })}</p>}
          </div>

          <div>
            <label className={labelClass}>{tr('Result')}{' '}{order.unit ? `(${order.unit})` : ''} *
            </label>
            <input
              type={isText ? 'text' : 'number'}
              step="any"
              value={value}
              onChange={(e) => setValue(e.target.value)}
              maxLength={200}
              className={inputClass}
              placeholder={isText ? tr('e.g. Negative, Positive') : tr('Enter a number')}
              required
            />
          </div>

          {isText && (
            <div>
              <label className={labelClass}>{tr('Interpretation')}</label>
              <select value={flag} onChange={(e) => setFlag(e.target.value)} className={inputClass}>
                <option value="">{tr('Not specified')}</option>
                <option value="NORMAL">{tr('Normal')}</option>
                <option value="ABNORMAL">{tr('Abnormal')}</option>
              </select>
            </div>
          )}

          <div>
            <label className={labelClass}>{tr('Comments')}</label>
            <textarea value={comments} onChange={(e) => setComments(e.target.value)}
              rows={3} maxLength={500} className={inputClass} />
          </div>

          <div>
            <label className={labelClass}>{tr('Supporting report (optional)')}</label>
            <Attachments ownerType="LAB_ORDER" ownerId={order.id} canUpload canDelete />
          </div>

          <p className="text-xs text-slate-500">{tr('Results cannot be changed after saving.')}</p>

          <div className="flex justify-end gap-2">
            <button type="button" className={btnGhost} onClick={onClose}>{tr('Cancel')}</button>
            <button type="submit" disabled={saving} className={btnPrimary}>
              {saving ? tr('Saving...') : tr('Save result')}
            </button>
          </div>
        </form>
      )}
    </Modal>
  )
}
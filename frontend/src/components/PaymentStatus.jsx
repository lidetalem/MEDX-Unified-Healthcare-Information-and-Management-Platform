import { useCallback, useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import toast from 'react-hot-toast'
import api from '../api/axiosClient'
import { useAuth } from '../context/AuthContext'
import { useI18n } from '../i18n/useI18n'
import Modal from './Modal'
import { getErrorMessage } from '../utils/errors'
import { APPROVAL_TYPES, CHARGE_STATUS } from '../utils/status'
import { money } from '../utils/format'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../utils/styles'

/** Charges of the listed services, keyed by service id. Services that are free have no entry. */
export function useCharges(type, ids) {
  const [charges, setCharges] = useState({})
  const key = ids.join(',')
  const reload = useCallback(() => {
    if (!key) { setCharges({}); return }
    api.get('/clearance/status', { params: { type, ids: key } })
      .then(({ data }) => setCharges(Object.fromEntries(data.map((c) => [c.sourceId, c]))))
      .catch(() => setCharges({}))
  }, [type, key])
  useEffect(() => { reload() }, [reload])
  return [charges, reload]
}

const GRANTS = {
  DOCTOR: ['EMERGENCY'],
  CASHIER: ['INSURANCE', 'PARTIAL_PAYMENT'],
  INSTITUTION_ADMIN: ['EMERGENCY', 'INSURANCE', 'CREDIT', 'PARTIAL_PAYMENT'],
}
const NEEDS_REFERENCE = ['INSURANCE', 'CREDIT']

/** Status badge of one charge, with the approve and revoke actions the user's role allows. */
export default function PaymentStatus({ charge, onChanged }) {
  const { tr } = useI18n()
  const { user } = useAuth()
  const [mode, setMode] = useState(null)
  const [type, setType] = useState('')
  const [reason, setReason] = useState('')
  const [reference, setReference] = useState('')
  const [saving, setSaving] = useState(false)

  if (!charge) return null

  const types = GRANTS[user.role] || []
  const cleared = charge.status === 'PAID' || charge.status === 'APPROVED'
  const open = (next) => { setMode(next); setType(types[0] || ''); setReason(''); setReference('') }

  const submit = async (e) => {
    e.preventDefault()
    e.stopPropagation()
    setSaving(true)
    try {
      await api.post(`/clearance/charges/${charge.itemId}/${mode}`,
        mode === 'authorize' ? { type, reason, reference } : { reason })
      toast.success(tr(mode === 'authorize' ? 'Approval recorded' : 'Approval revoked'))
      setMode(null)
      onChanged?.()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <span className="inline-flex flex-wrap items-center gap-2">
      <span title={charge.authReason || money(charge.amount)}
        className={`rounded-full px-2 py-0.5 text-xs font-medium ${CHARGE_STATUS[charge.status].cls}`}>
        {tr(CHARGE_STATUS[charge.status].label)}
        {charge.status === 'APPROVED' && ` · ${tr(APPROVAL_TYPES[charge.authType])}`}
      </span>
      {!cleared && types.length > 0 && (
        <button type="button" className="text-xs text-blue-700 hover:underline" onClick={() => open('authorize')}>
          {tr('Approve without full payment')}
        </button>
      )}
      {charge.status === 'APPROVED' && types.includes(charge.authType) && (
        <button type="button" className="text-xs text-red-600 hover:underline" onClick={() => open('revoke')}>
          {tr('Revoke')}
        </button>
      )}

      {mode && createPortal(
      <Modal open={!!mode} onClose={() => setMode(null)}
        title={mode === 'revoke' ? 'Revoke approval' : 'Approve service'}>
        <form onSubmit={submit} className="space-y-3 text-left text-sm">
          <p className="text-slate-600">{charge.description} · {money(charge.amount)}</p>
          {mode === 'authorize' && (
            <>
              <div>
                <label className={labelClass}>{tr('Approval type')}</label>
                <select value={type} onChange={(e) => setType(e.target.value)} className={inputClass}>
                  {types.map((t) => <option key={t} value={t}>{tr(APPROVAL_TYPES[t])}</option>)}
                </select>
              </div>
              <div>
                <label className={labelClass}>{tr('Reference')}{NEEDS_REFERENCE.includes(type) ? ' *' : ''}</label>
                <input value={reference} onChange={(e) => setReference(e.target.value)} maxLength={80}
                  required={NEEDS_REFERENCE.includes(type)} className={inputClass}
                  placeholder={tr('Policy, claim or agreement number')} />
              </div>
            </>
          )}
          <div>
            <label className={labelClass}>{tr('Reason')} *</label>
            <textarea value={reason} onChange={(e) => setReason(e.target.value)} required minLength={5}
              maxLength={300} rows={3} className={inputClass} />
          </div>
          <p className="text-xs text-slate-500">{tr('Your name, the date and the reason are recorded. A verbal promise to pay is not a valid reason.')}</p>
          <div className="flex justify-end gap-2">
            <button type="button" className={btnGhost} onClick={() => setMode(null)}>{tr('Cancel')}</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{tr('Confirm')}</button>
          </div>
        </form>
      </Modal>, document.body)}
    </span>
  )
}

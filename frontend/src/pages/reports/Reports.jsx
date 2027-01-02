import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import api from '../../api/axiosClient'
import { getErrorMessage } from '../../utils/errors'
import { addDays, todayStr } from '../../utils/dates'
import { money } from '../../utils/format'
import { inputClass, labelClass } from '../../utils/styles'

function Card({ label, value, sub }) {
  const { tr } = useI18n()
  return (
    <div className="rounded-2xl bg-white p-5 shadow-sm">
      <p className="text-xs uppercase tracking-wide text-slate-500">{tr(label)}</p>
      <p className="mt-1 text-2xl font-semibold text-slate-800">{value}</p>
      {sub && <p className="text-xs text-slate-500">{sub}</p>}
    </div>
  )
}

export default function Reports() {
  const { tr } = useI18n()
  const [from, setFrom] = useState(addDays(todayStr(), -29))
  const [to, setTo] = useState(todayStr())
  const [s, setS] = useState(null)

  useEffect(() => {
    api.get('/reports/summary', { params: { from, to } })
      .then((r) => setS(r.data)).catch((err) => toast.error(getErrorMessage(err)))
  }, [from, to])

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Reports')}</h1>
        <div className="flex gap-3">
          <div><label className={labelClass}>{tr('From')}</label><input type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} className={inputClass} /></div>
          <div><label className={labelClass}>{tr('To')}</label><input type="date" value={to} min={from} max={todayStr()} onChange={(e) => setTo(e.target.value)} className={inputClass} /></div>
        </div>
      </div>
      {!s ? <p className="text-sm text-slate-500">{tr('Loading...')}</p> : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card label={tr('New patients')} value={s.newPatients} />
          <Card label={tr('Consultations completed')} value={s.consultations} />
          <Card label={tr('Laboratory orders')} value={s.labOrders} />
          <Card label={tr('Prescriptions')} value={s.prescriptions} />
          <Card label={tr('Referrals sent')} value={s.referralsSent} sub={tr('{count} received', { count: s.referralsReceived })} />
          <Card label={tr('Invoices')} value={s.invoices} />
          <Card label={tr('Revenue collected')} value={money(s.revenue)} sub={tr('Outstanding now: {amount}', { amount: money(s.outstanding) })} />
        </div>
      )}
    </div>
  )
}

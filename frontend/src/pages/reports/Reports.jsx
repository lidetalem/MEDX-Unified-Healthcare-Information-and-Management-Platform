import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import api from '../../api/axiosClient'
import { getErrorMessage } from '../../utils/errors'
import { addDays, todayStr } from '../../utils/dates'
import { money } from '../../utils/format'
import { inputClass, labelClass } from '../../utils/styles'

function Card({ label, value, sub }) {
  return (
    <div className="rounded-2xl bg-white p-5 shadow-sm">
      <p className="text-xs uppercase tracking-wide text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-semibold text-slate-800">{value}</p>
      {sub && <p className="text-xs text-slate-500">{sub}</p>}
    </div>
  )
}

export default function Reports() {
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
        <h1 className="text-2xl font-semibold text-slate-800">Reports</h1>
        <div className="flex gap-3">
          <div><label className={labelClass}>From</label><input type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} className={inputClass} /></div>
          <div><label className={labelClass}>To</label><input type="date" value={to} min={from} max={todayStr()} onChange={(e) => setTo(e.target.value)} className={inputClass} /></div>
        </div>
      </div>
      {!s ? <p className="text-sm text-slate-500">Loading...</p> : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card label="New patients" value={s.newPatients} />
          <Card label="Consultations completed" value={s.consultations} />
          <Card label="Laboratory orders" value={s.labOrders} />
          <Card label="Imaging studies" value={s.radiologyStudies} />
          <Card label="Prescriptions" value={s.prescriptions} />
          <Card label="Referrals sent" value={s.referralsSent} sub={`${s.referralsReceived} received`} />
          <Card label="Invoices" value={s.invoices} />
          <Card label="Revenue collected" value={money(s.revenue)} sub={`Outstanding now: ${money(s.outstanding)}`} />
        </div>
      )}
    </div>
  )
}

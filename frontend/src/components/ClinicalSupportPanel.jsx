import { useState } from 'react'
import toast from 'react-hot-toast'
import { AlertTriangle, Info, OctagonAlert, Sparkles } from 'lucide-react'
import api from '../api/axiosClient'
import { getErrorMessage } from '../utils/errors'
import { btnGhost } from '../utils/styles'

const SEVERITY = {
  CRITICAL: { icon: OctagonAlert, cls: 'bg-red-50 text-red-800' },
  WARNING: { icon: AlertTriangle, cls: 'bg-amber-50 text-amber-800' },
  INFO: { icon: Info, cls: 'bg-slate-50 text-slate-700' },
}

/** Safety alerts from the recorded data, plus an optional written summary from the language model. */
export default function ClinicalSupportPanel({ encounterId }) {
  const [res, setRes] = useState(null)
  const [busy, setBusy] = useState(false)

  const run = async (summary) => {
    setBusy(true)
    try {
      const { data } = await api.get(`/ai/clinical-support/${encounterId}`, { params: { summary }, timeout: 120000 })
      setRes(data)
      if (summary && data.aiAvailable && !data.aiSummary) toast.error('The AI model did not answer. Showing alerts only.')
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="rounded-2xl bg-white p-6 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-800"><Sparkles size={16} /> Clinical support</h2>
        <div className="flex gap-2">
          <button onClick={() => run(false)} disabled={busy} className={btnGhost}>Check alerts</button>
          <button onClick={() => run(true)} disabled={busy} className={btnGhost}>{busy ? 'Working...' : 'Alerts and AI summary'}</button>
        </div>
      </div>
      {!res && <p className="mt-3 text-sm text-slate-500">Checks vital signs, results and prescriptions for things worth a second look.</p>}
      {res && (
        <div className="mt-3 space-y-3">
          {res.alerts.length === 0 && <p className="text-sm text-green-700">No alerts for the data recorded so far.</p>}
          <ul className="space-y-2">
            {res.alerts.map((a, i) => {
              const S = SEVERITY[a.severity] || SEVERITY.INFO
              return (
                <li key={i} className={`flex items-start gap-2 rounded-lg px-3 py-2 text-sm ${S.cls}`}>
                  <S.icon size={16} className="mt-0.5 shrink-0" /> {a.message}
                </li>
              )
            })}
          </ul>
          {res.aiSummary && (
            <div className="rounded-lg border border-blue-100 bg-blue-50/50 p-3 text-sm text-slate-800">
              <p className="mb-1 text-xs font-semibold uppercase text-blue-700">AI summary</p>
              <p className="whitespace-pre-wrap">{res.aiSummary}</p>
            </div>
          )}
          {!res.aiAvailable && <p className="text-xs text-slate-400">AI summaries are not set up on this server.</p>}
          <p className="text-xs text-slate-400">{res.disclaimer}</p>
        </div>
      )}
    </div>
  )
}

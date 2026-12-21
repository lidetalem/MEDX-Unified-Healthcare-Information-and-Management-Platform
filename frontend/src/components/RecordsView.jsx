import { dateTime } from '../utils/format'
import { MODALITY } from '../utils/status'
import { FLAG } from '../utils/lab'

function Section({ title, children, empty, count }) {
  return (
    <div>
      <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">{title} ({count})</h3>
      {count === 0 ? <p className="text-sm text-slate-500">{empty}</p> : children}
    </div>
  )
}

/** Read-only medical history from several institutions (RecordsResponse from the API). */
export default function RecordsView({ records }) {
  const has = (s) => records.scopes.includes(s)
  return (
    <div className="space-y-6 text-sm">
      {has('DIAGNOSES') && (
        <Section title="Consultations" count={records.encounters.length} empty="No consultations.">
          <ul className="divide-y divide-slate-100">
            {records.encounters.map((e) => (
              <li key={e.id} className="py-2">
                <span className="font-medium text-slate-800">{e.visitDate?.slice(0, 10)}</span>
                <span className="ml-2 text-slate-500">{e.institutionName}{e.doctorName ? `, ${e.doctorName}` : ''}</span>
                <p className="text-slate-700">{e.diagnosis || e.chiefComplaint || 'No diagnosis recorded'}</p>
                {e.notes && <p className="text-xs text-slate-500">{e.notes}</p>}
              </li>
            ))}
          </ul>
        </Section>
      )}
      {has('LAB_RESULTS') && (
        <Section title="Laboratory results" count={records.labResults.length} empty="No results.">
          <ul className="divide-y divide-slate-100">
            {records.labResults.map((l, i) => (
              <li key={i} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span className="text-slate-800">{l.testName}
                  <span className="ml-2 text-xs text-slate-500">{l.institutionName}, {l.resultedAt?.slice(0, 10)}</span></span>
                <span className="flex items-center gap-2">
                  <span className="font-medium">{l.value}{l.unit ? ` ${l.unit}` : ''}</span>
                  {l.flag && FLAG[l.flag] && <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${FLAG[l.flag].cls}`}>{FLAG[l.flag].label}</span>}
                </span>
              </li>
            ))}
          </ul>
        </Section>
      )}
      {has('IMAGING') && (
        <Section title="Imaging reports" count={records.imaging.length} empty="No imaging reports.">
          <ul className="divide-y divide-slate-100">
            {records.imaging.map((m, i) => (
              <li key={i} className="py-2">
                <span className="font-medium text-slate-800">{m.examName}</span>
                <span className="ml-2 text-xs text-slate-500">{MODALITY[m.modality]}, {m.bodyPart}, {m.institutionName}, {m.reportedAt?.slice(0, 10)}</span>
                <p className="text-slate-700">{m.findings}</p>
                <p className="text-slate-800"><span className="font-medium">Impression:</span> {m.impression}</p>
              </li>
            ))}
          </ul>
        </Section>
      )}
      {has('PRESCRIPTIONS') && (
        <Section title="Prescriptions" count={records.prescriptions.length} empty="No prescriptions.">
          <ul className="divide-y divide-slate-100">
            {records.prescriptions.map((p, i) => (
              <li key={i} className="py-2">
                <span className="text-xs text-slate-500">{p.prescribedAt?.slice(0, 10)} - {p.institutionName}{p.doctorName ? `, ${p.doctorName}` : ''}</span>
                <ul className="mt-1 list-disc pl-5 text-slate-700">{p.items.map((it, j) => <li key={j}>{it}</li>)}</ul>
              </li>
            ))}
          </ul>
        </Section>
      )}
      {records.invoices.length > 0 && (
        <Section title="Invoices" count={records.invoices.length} empty="">
          <ul className="divide-y divide-slate-100">
            {records.invoices.map((i, k) => (
              <li key={k} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span>{i.invoiceNo} <span className="text-xs text-slate-500">{i.institutionName}, {dateTime(i.createdAt)}</span></span>
                <span>{Number(i.paid).toFixed(2)} / {Number(i.total).toFixed(2)} ETB - {i.status}</span>
              </li>
            ))}
          </ul>
        </Section>
      )}
    </div>
  )
}

import { useI18n } from '../../i18n/useI18n'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import toast from 'react-hot-toast'
import { ArrowRightLeft, Ban, BellRing, Plus, Siren, Stethoscope, UserX } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { QUEUE_MANAGE_ROLES } from '../../utils/roles'
import { QUEUE_STATUS } from '../../utils/status'
import { timeOf } from '../../utils/dates'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

function JoinModal({ open, presetPatient, onClose, onSaved }) {
  const { tr } = useI18n()
  const [search, setSearch] = useState('')
  const [results, setResults] = useState([])
  const [patient, setPatient] = useState(null)
  const [departments, setDepartments] = useState([])
  const [doctors, setDoctors] = useState([])
  const [form, setForm] = useState({ departmentId: '', doctorId: '', priority: 'NORMAL', reason: '' })
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setSearch(''); setResults([]); setPatient(presetPatient || null)
    setForm({ departmentId: '', doctorId: '', priority: 'NORMAL', reason: '' })
    api.get('/departments').then((r) => setDepartments(r.data)).catch(() => {})
  }, [open, presetPatient])

  useEffect(() => {
    if (!open || search.trim().length < 2) { setResults([]); return }
    const t = setTimeout(() => {
      api.get('/patients', { params: { search: search.trim(), size: 6 } })
        .then((r) => setResults(r.data.content)).catch(() => {})
    }, 300)
    return () => clearTimeout(t)
  }, [search, open])

  useEffect(() => {
    if (!open || !form.departmentId) { setDoctors([]); return }
    api.get('/queue/doctors', { params: { departmentId: form.departmentId } })
      .then((r) => setDoctors(r.data)).catch(() => setDoctors([]))
  }, [form.departmentId, open])

  const submit = async (e) => {
    e.preventDefault()
    if (!patient) { toast.error(tr('Select a patient')); return }
    setSaving(true)
    try {
      const { data } = await api.post('/queue', {
        patientId: patient.id, departmentId: Number(form.departmentId), doctorId: Number(form.doctorId),
        priority: form.priority, reason: form.reason || null,
      })
      toast.success(tr('Ticket {ticket} issued', { ticket: data.ticket }))
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={open} onClose={onClose} title={tr('Add patient to queue')}>
      <form onSubmit={submit} className="space-y-4">
        {patient ? (
          <div className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2 text-sm">
            <span><span className="font-medium text-slate-800">{patient.fullName}</span>
              <span className="ml-2 font-mono text-xs text-slate-500">{patient.mrn}</span></span>
            {!presetPatient && <button type="button" onClick={() => setPatient(null)} className="text-xs text-blue-700 hover:underline">{tr('Change')}</button>}
          </div>
        ) : (
          <div>
            <label className={labelClass}>{tr('Patient *')}</label>
            <input value={search} onChange={(e) => setSearch(e.target.value)} className={inputClass}
              placeholder={tr('Search by name, MRN or phone...')} autoFocus />
            {results.length > 0 && (
              <ul className="mt-1 max-h-44 overflow-y-auto rounded-lg border border-slate-200">
                {results.map((p) => (
                  <li key={p.id}>
                    <button type="button" onClick={() => setPatient(p)} className="block w-full px-3 py-2 text-left text-sm hover:bg-slate-50">
                      {p.fullName} <span className="ml-2 font-mono text-xs text-slate-500">{p.mrn}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className={labelClass}>{tr('Department *')}</label>
            <select value={form.departmentId} onChange={(e) => setForm({ ...form, departmentId: e.target.value, doctorId: '' })}
              className={inputClass} required>
              <option value="">{tr('Select department')}</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </div>
          <div>
            <label className={labelClass}>{tr('Doctor *')}</label>
            <select value={form.doctorId} onChange={(e) => setForm({ ...form, doctorId: e.target.value })}
              className={inputClass} required disabled={!form.departmentId}>
              <option value="">{tr('Select doctor')}</option>
              {doctors.map((d) => <option key={d.id} value={d.id}>{tr('{name} ({waiting} waiting)', { name: d.name, waiting: d.waiting })}</option>)}
            </select>
          </div>
          <div>
            <label className={labelClass}>{tr('Priority')}</label>
            <select value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })} className={inputClass}>
              <option value="NORMAL">{tr('Normal')}</option>
              <option value="EMERGENCY">{tr('Emergency')}</option>
            </select>
          </div>
          <div>
            <label className={labelClass}>{tr('Reason')}</label>
            <input value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} className={inputClass} maxLength={200} />
          </div>
        </div>
        {departments.length === 0 && <p className="text-xs text-amber-700">{tr('No departments yet. Ask the administrator to create them.')}</p>}
        <div className="flex justify-end gap-2">
          <button type="button" onClick={onClose} className={btnGhost}>{tr('Cancel')}</button>
          <button type="submit" disabled={saving} className={btnPrimary}>{saving ? tr('Saving...') : tr('Issue ticket')}</button>
        </div>
      </form>
    </Modal>
  )
}

function TransferModal({ entry, onClose, onSaved }) {
  const { tr } = useI18n()
  const [departments, setDepartments] = useState([])
  const [doctors, setDoctors] = useState([])
  const [form, setForm] = useState({ departmentId: '', doctorId: '' })
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!entry) return
    setForm({ departmentId: String(entry.departmentId), doctorId: '' })
    api.get('/departments').then((r) => setDepartments(r.data)).catch(() => {})
  }, [entry])

  useEffect(() => {
    if (!entry || !form.departmentId) return
    api.get('/queue/doctors', { params: { departmentId: form.departmentId } })
      .then((r) => setDoctors(r.data)).catch(() => setDoctors([]))
  }, [entry, form.departmentId])

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      await api.put(`/queue/${entry.id}/transfer`, { departmentId: Number(form.departmentId), doctorId: Number(form.doctorId) })
      toast.success(tr('Patient transferred'))
      onSaved()
      onClose()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal open={!!entry} onClose={onClose} title={tr('Transfer {patientName}', { patientName: entry?.patientName || '' })}>
      <form onSubmit={submit} className="space-y-4">
        <div>
          <label className={labelClass}>{tr('Department')}</label>
          <select value={form.departmentId} onChange={(e) => setForm({ departmentId: e.target.value, doctorId: '' })} className={inputClass}>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </div>
        <div>
          <label className={labelClass}>{tr('Doctor *')}</label>
          <select value={form.doctorId} onChange={(e) => setForm({ ...form, doctorId: e.target.value })} className={inputClass} required>
            <option value="">{tr('Select doctor')}</option>
            {doctors.map((d) => <option key={d.id} value={d.id}>{tr('{name} ({waiting} waiting)', { name: d.name, waiting: d.waiting })}</option>)}
          </select>
        </div>
        <div className="flex justify-end gap-2">
          <button type="button" onClick={onClose} className={btnGhost}>{tr('Cancel')}</button>
          <button type="submit" disabled={saving} className={btnPrimary}>{saving ? tr('Saving...') : tr('Transfer')}</button>
        </div>
      </form>
    </Modal>
  )
}

export default function Queue() {
  const { tr } = useI18n()
  const { user } = useAuth()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const isDoctor = user.role === 'DOCTOR'
  const canManage = QUEUE_MANAGE_ROLES.includes(user.role)

  const [departments, setDepartments] = useState([])
  const [departmentId, setDepartmentId] = useState('')
  const [entries, setEntries] = useState([])
  const [loading, setLoading] = useState(true)
  const [joinOpen, setJoinOpen] = useState(false)
  const [preset, setPreset] = useState(null)
  const [transfer, setTransfer] = useState(null)
  const timer = useRef(null)

  const load = async () => {
    try {
      const { data } = await api.get('/queue', { params: { departmentId: departmentId || undefined } })
      setEntries(data)
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Failed to load the queue')))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
    timer.current = setInterval(load, 15000)
    return () => clearInterval(timer.current)
  }, [departmentId])

  useEffect(() => {
    api.get('/departments').then((r) => setDepartments(r.data)).catch(() => {})
  }, [])

  // /queue?add=<patientId> opens the form for that patient
  useEffect(() => {
    const add = params.get('add')
    if (!add || !canManage) return
    api.get(`/patients/${add}`).then(({ data }) => { setPreset(data); setJoinOpen(true) }).catch(() => {})
    setParams({}, { replace: true })
  }, [])

  const act = async (fn, okMsg) => {
    try {
      const res = await fn()
      if (okMsg) toast.success(okMsg)
      load()
      return res
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  const callNext = () => act(() => api.post('/queue/call-next'), tr('Next patient called'))
  const start = async (e) => {
    const res = await act(() => api.post(`/queue/${e.id}/start`))
    if (res?.data?.encounterId) navigate(`/encounters/${res.data.encounterId}`)
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{isDoctor ? tr('My queue') : tr('Patient queue')}</h1>
        <div className="flex flex-wrap items-center gap-2">
          {!isDoctor && (
            <select value={departmentId} onChange={(e) => setDepartmentId(e.target.value)} className={`${inputClass} max-w-[14rem]`}>
              <option value="">{tr('All departments')}</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          )}
          {isDoctor && <button onClick={callNext} className={btnPrimary}><BellRing size={16} />{' '}{tr('Call next')}</button>}
          {canManage && <button onClick={() => { setPreset(null); setJoinOpen(true) }} className={btnPrimary}><Plus size={16} />{' '}{tr('Add to queue')}</button>}
        </div>
      </div>

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">{tr('Ticket')}</th>
              <th className="px-4 py-3">{tr('Patient')}</th>
              {!isDoctor && <th className="px-4 py-3">{tr('Doctor')}</th>}
              <th className="px-4 py-3">{tr('Arrived')}</th>
              <th className="px-4 py-3">{tr('Status')}</th>
              <th className="px-4 py-3 text-right">{tr('Actions')}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('Loading...')}</td></tr>}
            {!loading && entries.length === 0 && <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('Nobody is waiting')}</td></tr>}
            {entries.map((q) => {
              const open = q.status === 'WAITING' || q.status === 'CALLED'
              return (
                <tr key={q.id} className="hover:bg-slate-50">
                  <td className="px-4 py-3">
                    <span className="font-mono font-semibold text-slate-800">{q.ticket}</span>
                    {q.priority === 'EMERGENCY' && (
                      <span className="ml-2 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">{tr('Emergency')}</span>
                    )}
                    <span className="block text-xs text-slate-500">{q.departmentName}</span>
                  </td>
                  <td className="px-4 py-3">
                    <Link to={`/patients/${q.patientId}`} className="font-medium text-blue-700 hover:underline">{q.patientName}</Link>
                    <span className="ml-2 font-mono text-xs text-slate-500">{q.patientMrn}</span>
                    {q.reason && <span className="block text-xs text-slate-500">{q.reason}</span>}
                  </td>
                  {!isDoctor && <td className="px-4 py-3">{q.doctorName}</td>}
                  <td className="px-4 py-3 text-slate-600">{timeOf(q.createdAt)}</td>
                  <td className="px-4 py-3">
                    <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${QUEUE_STATUS[q.status].cls}`}>{tr(QUEUE_STATUS[q.status].label)}</span>
                    {q.status === 'WAITING' && <span className="ml-2 text-xs text-slate-500">{tr('{ahead} ahead', { ahead: q.ahead })}</span>}
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex justify-end gap-1">
                      {isDoctor && open && (
                        <button title={tr('Call')} onClick={() => act(() => api.post(`/queue/${q.id}/call`), 'Patient called')}
                          className="rounded p-2 text-slate-600 hover:bg-slate-100"><BellRing size={16} /></button>
                      )}
                      {isDoctor && (open || q.status === 'IN_CONSULTATION') && (
                        <button title={tr('Start consultation')} onClick={() => start(q)} className="rounded p-2 text-blue-700 hover:bg-blue-50">
                          <Stethoscope size={16} />
                        </button>
                      )}
                      {canManage && q.status === 'WAITING' && q.priority !== 'EMERGENCY' && (
                        <button title={tr('Mark as emergency')} onClick={() => act(() => api.patch(`/queue/${q.id}/priority`, { priority: 'EMERGENCY' }))}
                          className="rounded p-2 text-red-600 hover:bg-red-50"><Siren size={16} /></button>
                      )}
                      {canManage && open && (
                        <button title={tr('Transfer')} onClick={() => setTransfer(q)} className="rounded p-2 text-slate-600 hover:bg-slate-100">
                          <ArrowRightLeft size={16} />
                        </button>
                      )}
                      {open && (canManage || isDoctor) && (
                        <button title={tr('No show')} onClick={() => act(() => api.post(`/queue/${q.id}/no-show`))}
                          className="rounded p-2 text-slate-600 hover:bg-slate-100"><UserX size={16} /></button>
                      )}
                      {canManage && open && (
                        <button title={tr('Cancel')} onClick={() => window.confirm(tr('Remove this patient from the queue?')) && act(() => api.post(`/queue/${q.id}/cancel`))}
                          className="rounded p-2 text-red-600 hover:bg-red-50"><Ban size={16} /></button>
                      )}
                    </div>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <p className="text-xs text-slate-400">{tr('The list refreshes automatically every 15 seconds.')}</p>

      <JoinModal open={joinOpen} presetPatient={preset} onClose={() => setJoinOpen(false)} onSaved={load} />
      <TransferModal entry={transfer} onClose={() => setTransfer(null)} onSaved={load} />
    </div>
  )
}

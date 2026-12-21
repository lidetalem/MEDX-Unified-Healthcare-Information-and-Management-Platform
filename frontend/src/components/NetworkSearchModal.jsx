import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Globe2, Search, UserPlus } from 'lucide-react'
import api from '../api/axiosClient'
import Modal from './Modal'
import { getErrorMessage } from '../utils/errors'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../utils/styles'

/** Looks for a person who already has a MedNexus identity at another institution. */
export default function NetworkSearchModal({ open, onClose }) {
  const navigate = useNavigate()
  const [mode, setMode] = useState('ID')
  const [q, setQ] = useState('')
  const [name, setName] = useState({ firstName: '', lastName: '', dateOfBirth: '' })
  const [results, setResults] = useState(null)
  const [busy, setBusy] = useState(false)

  const reset = () => { setResults(null); setQ(''); setName({ firstName: '', lastName: '', dateOfBirth: '' }) }
  const close = () => { reset(); onClose() }

  const search = async (e) => {
    e.preventDefault()
    setBusy(true)
    try {
      const params = mode === 'ID' ? { q } : name
      const { data } = await api.get('/network/search', { params })
      setResults(data)
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const link = async (m) => {
    setBusy(true)
    try {
      const { data } = await api.post('/network/link', { globalPatientId: m.globalPatientId })
      toast.success(`Registered here (${data.mrn})`)
      close()
      navigate(`/patients/${data.id}`)
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Modal open={open} onClose={close} title="Find patient in the network" wide>
      <div className="space-y-4">
        <p className="text-sm text-slate-600">
          Search for a person who is already registered at another institution, so you do not create a second identity.
          Medical records are never shown here: you must ask the patient for permission afterwards.
        </p>
        <div className="flex gap-2 text-sm">
          {[['ID', 'Patient ID, government ID or phone'], ['NAME', 'Name and date of birth']].map(([v, l]) => (
            <button key={v} type="button" onClick={() => { setMode(v); setResults(null) }}
              className={`rounded-lg px-3 py-1.5 ${mode === v ? 'bg-blue-600 text-white' : 'bg-slate-100 text-slate-700'}`}>{l}</button>
          ))}
        </div>
        <form onSubmit={search} className="space-y-3">
          {mode === 'ID' ? (
            <input value={q} onChange={(e) => setQ(e.target.value)} className={inputClass} placeholder="MNX-0000000000, government ID or phone" required />
          ) : (
            <div className="grid gap-3 sm:grid-cols-3">
              <div><label className={labelClass}>First name</label>
                <input value={name.firstName} onChange={(e) => setName({ ...name, firstName: e.target.value })} className={inputClass} required /></div>
              <div><label className={labelClass}>Last name</label>
                <input value={name.lastName} onChange={(e) => setName({ ...name, lastName: e.target.value })} className={inputClass} required /></div>
              <div><label className={labelClass}>Date of birth</label>
                <input type="date" value={name.dateOfBirth} onChange={(e) => setName({ ...name, dateOfBirth: e.target.value })} className={inputClass} required /></div>
            </div>
          )}
          <button type="submit" disabled={busy} className={btnPrimary}><Search size={16} /> Search</button>
        </form>

        {results && results.length === 0 && (
          <p className="rounded-lg bg-slate-50 p-3 text-sm text-slate-600">
            No match in the network. You can register this person as a new patient.
          </p>
        )}
        {results && results.length > 0 && (
          <ul className="divide-y divide-slate-100 rounded-lg border border-slate-200">
            {results.map((m) => (
              <li key={m.globalPatientId} className="flex flex-wrap items-center justify-between gap-2 px-4 py-3 text-sm">
                <span>
                  <span className="font-medium text-slate-800">{m.fullName}</span>
                  <span className="ml-2 font-mono text-xs text-slate-500">{m.globalId}</span>
                  <span className="block text-xs text-slate-500">
                    {m.gender === 'MALE' ? 'Male' : 'Female'}, born {m.dateOfBirth}, phone {m.maskedPhone}
                    {' '}- known at {m.institutionCount} institution{m.institutionCount === 1 ? '' : 's'}
                  </span>
                </span>
                {m.registeredHere ? (
                  <button onClick={() => { close(); navigate(`/patients/${m.localPatientId}`) }} className={btnGhost}>Open local record</button>
                ) : (
                  <button onClick={() => link(m)} disabled={busy} className={btnPrimary}><UserPlus size={16} /> Register here</button>
                )}
              </li>
            ))}
          </ul>
        )}
        <div className="flex items-center justify-between text-xs text-slate-400">
          <span className="flex items-center gap-1"><Globe2 size={14} /> Every search is recorded in the audit log.</span>
          <button onClick={close} className={btnGhost}>Close</button>
        </div>
      </div>
    </Modal>
  )
}

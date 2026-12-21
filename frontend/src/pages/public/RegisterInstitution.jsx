import { useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { CheckCircle2, HeartPulse } from 'lucide-react'
import api from '../../api/axiosClient'
import { getErrorMessage } from '../../utils/errors'
import { inputClass, labelClass, btnPrimary } from '../../utils/styles'

const TYPES = [
  { value: 'HOSPITAL', label: 'Hospital' },
  { value: 'HEALTH_CENTER', label: 'Health Center' },
  { value: 'CLINIC', label: 'Clinic' },
  { value: 'PHARMACY', label: 'Pharmacy' },
]
const EMPTY = {
  name: '', type: 'HOSPITAL', region: '', city: '', phone: '', licenseNo: '', contactEmail: '',
  adminFullName: '', adminUsername: '', adminPassword: '',
}

export default function RegisterInstitution() {
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)
  const [done, setDone] = useState(false)

  const handleChange = (e) => setForm({ ...form, [e.target.name]: e.target.value })

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      await api.post('/public/institutions/register', form)
      setDone(true)
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  if (done) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
        <div className="w-full max-w-md rounded-2xl bg-white p-8 text-center shadow">
          <CheckCircle2 className="mx-auto text-green-600" size={44} />
          <h1 className="mt-4 text-xl font-semibold text-slate-800">Application received</h1>
          <p className="mt-2 text-sm text-slate-600">
            The MedNexus team will review your institution. You can sign in with the administrator account you
            just created as soon as it is approved.
          </p>
          <Link to="/login" className={`${btnPrimary} mt-6`}>Back to sign in</Link>
        </div>
      </div>
    )
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <form onSubmit={submit} className="w-full max-w-2xl space-y-5 rounded-2xl bg-white p-8 shadow">
        <div className="flex items-center gap-2 text-blue-700">
          <HeartPulse /> <span className="text-lg font-semibold">MedNexus</span>
        </div>
        <div>
          <h1 className="text-2xl font-semibold text-slate-800">Register your institution</h1>
          <p className="mt-1 text-sm text-slate-500">Join the healthcare network. Applications are reviewed before activation.</p>
        </div>

        <fieldset className="space-y-4">
          <legend className="text-sm font-semibold text-slate-700">Institution</legend>
          <div>
            <label className={labelClass}>Name *</label>
            <input name="name" value={form.name} onChange={handleChange} className={inputClass} required />
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className={labelClass}>Type</label>
              <select name="type" value={form.type} onChange={handleChange} className={inputClass}>
                {TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
              </select>
            </div>
            <div>
              <label className={labelClass}>License number *</label>
              <input name="licenseNo" value={form.licenseNo} onChange={handleChange} className={inputClass} required />
            </div>
            <div>
              <label className={labelClass}>Region</label>
              <input name="region" value={form.region} onChange={handleChange} className={inputClass} />
            </div>
            <div>
              <label className={labelClass}>City</label>
              <input name="city" value={form.city} onChange={handleChange} className={inputClass} />
            </div>
            <div>
              <label className={labelClass}>Phone</label>
              <input name="phone" value={form.phone} onChange={handleChange} className={inputClass} />
            </div>
            <div>
              <label className={labelClass}>Contact email *</label>
              <input name="contactEmail" type="email" value={form.contactEmail} onChange={handleChange}
                className={inputClass} required />
            </div>
          </div>
        </fieldset>

        <fieldset className="space-y-4">
          <legend className="text-sm font-semibold text-slate-700">Administrator account</legend>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className={labelClass}>Full name *</label>
              <input name="adminFullName" value={form.adminFullName} onChange={handleChange} className={inputClass} required />
            </div>
            <div>
              <label className={labelClass}>Username *</label>
              <input name="adminUsername" value={form.adminUsername} onChange={handleChange} className={inputClass} required />
            </div>
            <div className="sm:col-span-2">
              <label className={labelClass}>Password * (min 8 characters)</label>
              <input name="adminPassword" type="password" value={form.adminPassword} onChange={handleChange}
                className={inputClass} minLength={8} required />
            </div>
          </div>
        </fieldset>

        <div className="flex items-center justify-between">
          <Link to="/login" className="text-sm text-slate-600 hover:underline">Back to sign in</Link>
          <button type="submit" disabled={saving} className={btnPrimary}>{saving ? 'Submitting...' : 'Submit application'}</button>
        </div>
      </form>
    </div>
  )
}

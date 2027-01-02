import Preferences from '../../components/Preferences'
import { useI18n } from '../../i18n/useI18n'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import toast from 'react-hot-toast'
import { HeartPulse, KeyRound } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import { getErrorMessage } from '../../utils/errors'
import { inputClass, labelClass, btnPrimary } from '../../utils/styles'

export default function ActivateAccount() {
  const { tr } = useI18n()
  const { login } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ globalId: '', activationCode: '', username: '', email: '', password: '' })
  const [saving, setSaving] = useState(false)

  const handleChange = (e) => setForm({ ...form, [e.target.name]: e.target.value })

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      const { data } = await api.post('/auth/activate', form)
      login(data.token, data.user)
      toast.success(tr('Your account is ready'))
      navigate('/my', { replace: true })
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <Preferences floating />
      <form onSubmit={submit} className="w-full max-w-md space-y-4 rounded-2xl bg-white p-8 shadow">
        <div className="flex items-center gap-2 text-blue-700">
          <HeartPulse /> <span className="text-lg font-semibold">{tr('MedNexus')}</span>
        </div>
        <div>
          <h1 className="text-xl font-semibold text-slate-800">{tr('Activate your patient account')}</h1>
          <p className="mt-1 text-sm text-slate-500">{tr('Use the Patient ID and activation code printed for you at the hospital reception.')}</p>
        </div>
        <div>
          <label className={labelClass}>{tr('Patient ID *')}</label>
          <input name="globalId" value={form.globalId} onChange={handleChange} className={inputClass}
            placeholder={tr('MNX-0000000000')} required />
        </div>
        <div>
          <label className={labelClass}>{tr('Activation code *')}</label>
          <input name="activationCode" value={form.activationCode} onChange={handleChange}
            className={`${inputClass} uppercase tracking-widest`} maxLength={8} required />
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className={labelClass}>{tr('Choose a username *')}</label>
            <input name="username" value={form.username} onChange={handleChange} className={inputClass} required />
          </div>
          <div>
            <label className={labelClass}>{tr('Email')}</label>
            <input name="email" type="email" value={form.email} onChange={handleChange} className={inputClass} />
          </div>
        </div>
        <div>
          <label className={labelClass}>{tr('Password * (min 8 characters)')}</label>
          <input name="password" type="password" value={form.password} onChange={handleChange}
            className={inputClass} minLength={8} required />
        </div>
        <button type="submit" disabled={saving} className={`${btnPrimary} w-full justify-center`}>
          <KeyRound size={16} /> {saving ? tr('Activating...') : tr('Activate account')}
        </button>
        <p className="text-center text-sm"><Link to="/login" className="text-slate-600 hover:underline">{tr('Back to sign in')}</Link></p>
      </form>
    </div>
  )
}

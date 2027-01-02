import Preferences from '../../components/Preferences'
import { useI18n } from '../../i18n/useI18n'
import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { motion } from 'framer-motion'
import { Eye, EyeOff, HeartPulse, LogIn } from 'lucide-react'
import toast from 'react-hot-toast'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import { getErrorMessage } from '../../utils/errors'
import { inputClass, labelClass, btnPrimary } from '../../utils/styles'

export default function Login() {
  const { tr } = useI18n()
  const { login, isAuthenticated } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ username: '', password: '' })
  const [showPassword, setShowPassword] = useState(false)
  const [loading, setLoading] = useState(false)

  if (isAuthenticated) return <Navigate to="/dashboard" replace />

  const handleChange = (e) => setForm({ ...form, [e.target.name]: e.target.value })

  const handleSubmit = async (e) => {
    e.preventDefault()
    setLoading(true)
    try {
      const { data } = await api.post('/auth/login', form)
      login(data.token, data.user)
      toast.success(tr('Welcome, {fullName}', { fullName: data.user.fullName }))
      navigate('/dashboard', { replace: true })
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Login failed')))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-100 p-4">
      <Preferences floating />
      <motion.div
        initial={{ opacity: 0, y: 16 }}
        animate={{ opacity: 1, y: 0 }}
        className="grid w-full max-w-3xl overflow-hidden rounded-2xl bg-white shadow md:grid-cols-2"
      >
        <div className="hidden flex-col justify-center bg-blue-600 p-8 text-white md:flex">
          <HeartPulse size={40} />
          <h1 className="mt-4 text-3xl font-semibold">{tr('MedNexus')}</h1>
          <p className="mt-2 text-sm text-blue-100">{tr('Healthcare information management for your institution.')}</p>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4 p-8">
          <h2 className="text-xl font-semibold text-slate-800">{tr('Sign in')}</h2>

          <div>
            <label className={labelClass}>{tr('Username')}</label>
            <input
              name="username"
              value={form.username}
              onChange={handleChange}
              className={inputClass}
              placeholder={tr('Enter username')}
              autoComplete="username"
              required
            />
          </div>

          <div>
            <label className={labelClass}>{tr('Password')}</label>
            <div className="relative">
              <input
                name="password"
                type={showPassword ? 'text' : 'password'}
                value={form.password}
                onChange={handleChange}
                className={`${inputClass} pr-10`}
                placeholder={tr('Enter password')}
                autoComplete="current-password"
                required
              />
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-500"
              >
                {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
              </button>
            </div>
          </div>

          <button type="submit" disabled={loading} className={`${btnPrimary} w-full justify-center`}>
            <LogIn size={16} /> {loading ? tr('Signing in...') : tr('Sign in')}
          </button>

          <div className="space-y-1 border-t border-slate-100 pt-4 text-center text-sm text-slate-600">
            <p>{tr('Patient?')}{' '}<Link to="/activate" className="text-blue-700 hover:underline">{tr('Activate your account')}</Link></p>
            <p>{tr('Hospital or clinic?')}{' '}<Link to="/register-institution" className="text-blue-700 hover:underline">{tr('Register your institution')}</Link></p>
          </div>
        </form>
      </motion.div>
    </div>
  )
}
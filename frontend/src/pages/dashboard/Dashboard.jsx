import { useI18n } from '../../i18n/useI18n'
import { Building2, Users, Stethoscope, CalendarDays, ClipboardList, FlaskConical, Pill, Ticket, Receipt, Send } from 'lucide-react'
import {
  APPOINTMENT_VIEW_ROLES, CLINICAL_VIEW_ROLES, LAB_VIEW_ROLES, PATIENT_VIEW_ROLES,
  PHARMACY_VIEW_ROLES, ROLE_LABELS,
} from '../../utils/roles'
import { Link, Navigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'

export default function Dashboard() {
  const { tr } = useI18n()
  const { user } = useAuth()
  if (user.role === 'PATIENT') return <Navigate to="/my" replace />
  const isSuper = user.role === 'SUPER_ADMIN'
  const isAdmin = isSuper || user.role === 'INSTITUTION_ADMIN'

  return (
    <div className="space-y-6">
      <div className="rounded-2xl bg-white p-6 shadow-sm">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Welcome, {fullName}', { fullName: user.fullName })}</h1>
        <p className="mt-1 text-sm text-slate-500">
          {tr(ROLE_LABELS[user.role])} · {user.institutionName || tr('Platform Administration')}
        </p>
      </div>

            <div className="grid gap-4 sm:grid-cols-2">
        {PATIENT_VIEW_ROLES.includes(user.role) && (
          <Link to="/patients" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <Stethoscope className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Patients')}</p>
            <p className="text-sm text-slate-500">{tr('Search, register and view patient records.')}</p>
          </Link>
        )}
        {APPOINTMENT_VIEW_ROLES.includes(user.role) && (
          <Link to="/appointments" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <CalendarDays className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Appointments')}</p>
            <p className="text-sm text-slate-500">
              {user.role === 'DOCTOR' ? tr('See your schedule for the day.') : tr('Book and manage appointments.')}
            </p>
          </Link>
        )}
               {CLINICAL_VIEW_ROLES.includes(user.role) && (
          <Link to="/encounters" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <ClipboardList className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Consultations')}</p>
            <p className="text-sm text-slate-500">{tr('Vitals, diagnosis and clinical notes.')}</p>
          </Link>
        )}
                {LAB_VIEW_ROLES.includes(user.role) && (
          <Link to="/lab" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <FlaskConical className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Laboratory')}</p>
            <p className="text-sm text-slate-500">
              {user.role === 'LAB_TECHNICIAN' ? tr('Work list, samples and results.') : tr('Lab orders and results.')}
            </p>
          </Link>
        )}
                {PHARMACY_VIEW_ROLES.includes(user.role) && (
                  <Link to="/pharmacy" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
                    <Pill className="text-blue-600" />
                    <p className="mt-3 font-medium text-slate-800">{tr('Pharmacy')}</p>
                    <p className="text-sm text-slate-500">
                      {user.role === 'PHARMACIST' ? tr('Prescriptions to dispense and stock.') : tr('Prescriptions and dispensing status.')}
                    </p>
                  </Link>
                )}

        {['INSTITUTION_ADMIN', 'RECEPTIONIST', 'DOCTOR', 'NURSE'].includes(user.role) && (
          <Link to="/queue" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <Ticket className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Queue')}</p>
            <p className="text-sm text-slate-500">{user.role === 'DOCTOR' ? tr('Call your next patient.') : tr('Tickets and waiting lists for today.')}</p>
          </Link>
        )}
        {['INSTITUTION_ADMIN', 'CASHIER'].includes(user.role) && (
          <Link to="/billing" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <Receipt className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Billing')}</p>
            <p className="text-sm text-slate-500">{tr('Invoices, payments and receipts.')}</p>
          </Link>
        )}
        {['INSTITUTION_ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST'].includes(user.role) && (
          <Link to="/referrals" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <Send className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Referrals')}</p>
            <p className="text-sm text-slate-500">{tr('Send and receive patient referrals.')}</p>
          </Link>
        )}
      </div>

      {isAdmin && (
        <div className="grid gap-4 sm:grid-cols-2">
          {isSuper && (
            <Link to="/institutions" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
              <Building2 className="text-blue-600" />
              <p className="mt-3 font-medium text-slate-800">{tr('Institutions')}</p>
              <p className="text-sm text-slate-500">{tr('Register and manage healthcare institutions.')}</p>
            </Link>
          )}
          <Link to="/users" className="rounded-2xl bg-white p-6 shadow-sm transition hover:shadow">
            <Users className="text-blue-600" />
            <p className="mt-3 font-medium text-slate-800">{tr('Users')}</p>
            <p className="text-sm text-slate-500">
              {isSuper ? tr('Create Institution Admin accounts.') : tr('Manage your institution staff accounts.')}
            </p>
          </Link>
        </div>
      )}
    </div>
  )
}
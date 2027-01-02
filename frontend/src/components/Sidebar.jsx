import { useI18n } from '../i18n/useI18n'
import {
  LayoutDashboard, Building2, Users, HeartPulse, Stethoscope, CalendarDays,
  ClipboardList, FlaskConical, ListChecks, Pill, Package, Tablets, Ticket, Send, Receipt,
  Network, BarChart3, ShieldAlert, Bell, ShieldCheck, FileText,
} from 'lucide-react'
import { NavLink } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import {
  PATIENT_VIEW_ROLES, APPOINTMENT_VIEW_ROLES, CLINICAL_VIEW_ROLES, LAB_VIEW_ROLES, LAB_MANAGE_ROLES,
  PHARMACY_VIEW_ROLES, PHARMACY_STOCK_ROLES, QUEUE_VIEW_ROLES,
  REFERRAL_VIEW_ROLES, BILLING_ROLES, ACCESS_REQUEST_ROLES, AUDIT_ROLES,
} from '../utils/roles'

const MENU = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard, roles: ['SUPER_ADMIN', 'INSTITUTION_ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST', 'LAB_TECHNICIAN', 'PHARMACIST'] },
  { to: '/my', label: 'My health', icon: HeartPulse, roles: ['PATIENT'] },
  { to: '/my/records', label: 'My records', icon: FileText, roles: ['PATIENT'] },
  { to: '/my/access', label: 'Record access', icon: ShieldCheck, roles: ['PATIENT'] },
  { to: '/patients', label: 'Patients', icon: Stethoscope, roles: PATIENT_VIEW_ROLES },
  { to: '/queue', label: 'Queue', icon: Ticket, roles: QUEUE_VIEW_ROLES },
  { to: '/appointments', label: 'Appointments', icon: CalendarDays, roles: APPOINTMENT_VIEW_ROLES },
  { to: '/encounters', label: 'Consultations', icon: ClipboardList, roles: CLINICAL_VIEW_ROLES },
  { to: '/lab', label: 'Laboratory', icon: FlaskConical, roles: LAB_VIEW_ROLES },
  { to: '/lab/tests', label: 'Lab tests', icon: ListChecks, roles: LAB_MANAGE_ROLES },
  { to: '/pharmacy', label: 'Pharmacy', icon: Pill, roles: PHARMACY_VIEW_ROLES },
  { to: '/pharmacy/stock', label: 'Stock', icon: Package, roles: PHARMACY_STOCK_ROLES },
  { to: '/pharmacy/medications', label: 'Medicines', icon: Tablets, roles: PHARMACY_STOCK_ROLES },
  { to: '/referrals', label: 'Referrals', icon: Send, roles: REFERRAL_VIEW_ROLES },
  { to: '/network/requests', label: 'Access requests', icon: Network, roles: ACCESS_REQUEST_ROLES },
  { to: '/billing', label: 'Billing', icon: Receipt, roles: BILLING_ROLES },
  { to: '/reports', label: 'Reports', icon: BarChart3, roles: ['INSTITUTION_ADMIN'] },
  { to: '/departments', label: 'Departments', icon: Building2, roles: ['INSTITUTION_ADMIN'] },
  { to: '/institutions', label: 'Institutions', icon: Building2, roles: ['SUPER_ADMIN'] },
  { to: '/common-medicines', label: 'Common medicines', icon: Tablets, roles: ['SUPER_ADMIN'] },
  { to: '/users', label: 'Users', icon: Users, roles: ['SUPER_ADMIN', 'INSTITUTION_ADMIN'] },
  { to: '/audit', label: 'Security log', icon: ShieldAlert, roles: AUDIT_ROLES },
  { to: '/notifications', label: 'Notifications', icon: Bell, roles: null },
]

export default function Sidebar({ open, onClose }) {
  const { tr } = useI18n()
  const { user } = useAuth()

  // Filter menu items according to user roles
  const items = MENU.filter(
    (item) => !item.roles || item.roles.includes(user.role)
  )

  return (
    <>
      {/* Mobile sidebar overlay */}
      {open && (
        <div
          className="fixed inset-0 z-30 bg-black/40 lg:hidden"
          onClick={onClose}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`app-sidebar fixed inset-y-0 left-0 z-40 flex w-64 shrink-0 flex-col bg-slate-900 text-slate-100 transition-transform
          lg:static lg:translate-x-0
          ${open ? 'translate-x-0' : '-translate-x-full'}`}
      >
        {/* Logo / Brand */}
        <div className="flex h-16 shrink-0 items-center gap-2 px-6 text-lg font-semibold">
          <HeartPulse className="text-blue-400" size={22} />{tr('MedNexus')}</div>

        {/* Navigation menu */}
        <nav className="mt-2 min-h-0 flex-1 space-y-1 overflow-y-auto px-3 pb-4">
          {items.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              end={to === '/lab' || to === '/pharmacy' || to === '/my'}
              onClick={onClose}
              className={({ isActive }) =>
                `flex items-center gap-3 rounded-lg px-3 py-2 text-sm transition-colors ${
                  isActive
                    ? 'bg-blue-600 text-white'
                    : 'text-slate-300 hover:bg-slate-800'
                }`
              }
            >
              <Icon size={18} />
              {tr(label)}
            </NavLink>
          ))}
        </nav>
      </aside>
    </>
  )
}

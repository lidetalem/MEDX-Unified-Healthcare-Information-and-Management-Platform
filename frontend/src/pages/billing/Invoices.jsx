import { useEffect, useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { ChevronLeft, ChevronRight, FilePlus, Search } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import { getErrorMessage } from '../../utils/errors'
import { BILLING_FINANCE_ROLES } from '../../utils/roles'
import { CURRENCY, INVOICE_STATUS, PAYMENT_METHODS, money } from '../../utils/billing'
import { dateOf, timeOf } from '../../utils/dates'
import { inputClass, btnGhost } from '../../utils/styles'

const PAGE_SIZE = 15

export default function Invoices() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const isCashier = user.role === 'CASHIER'
  const showSummary = BILLING_FINANCE_ROLES.includes(user.role)

  const [tab, setTab] = useState('invoices')
  const [summary, setSummary] = useState(null)

  // invoices
  const [filter, setFilter] = useState('UNPAID_ALL')
  const [query, setQuery] = useState('')
  const [debounced, setDebounced] = useState('')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)

  // ready to bill
  const [toBill, setToBill] = useState([])
  const [loadingBill, setLoadingBill] = useState(false)
  const [creating, setCreating] = useState(null)

  useEffect(() => {
    const t = setTimeout(() => { setDebounced(query); setPage(0) }, 300)
    return () => clearTimeout(t)
  }, [query])

  const loadInvoices = async () => {
    setLoading(true)
    try {
      const params = { search: debounced || undefined, page, size: PAGE_SIZE }
      if (filter === 'UNPAID_ALL') params.unpaid = true
      else if (filter) params.status = filter
      const { data } = await api.get('/billing/invoices', { params })
      setData(data)
    } catch (err) {
      toast.error(getErrorMessage(err, 'Failed to load invoices'))
    } finally {
      setLoading(false)
    }
  }

  const loadToBill = async () => {
    setLoadingBill(true)
    try {
      const { data } = await api.get('/billing/to-bill')
      setToBill(data)
    } catch (err) {
      toast.error(getErrorMessage(err, 'Failed to load consultations'))
    } finally {
      setLoadingBill(false)
    }
  }

  useEffect(() => { loadInvoices() }, [filter, debounced, page])
  useEffect(() => { if (tab === 'toBill') loadToBill() }, [tab])
  useEffect(() => {
    if (showSummary) api.get('/billing/summary').then((r) => setSummary(r.data)).catch(() => {})
  }, [])

  const createInvoice = async (row) => {
    setCreating(row.encounterId)
    try {
      const { data } = await api.post('/billing/invoices', { encounterId: row.encounterId })
      toast.success(`Invoice ${data.invoiceNo} created`)
      navigate(`/billing/invoices/${data.id}`)
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setCreating(null)
    }
  }

  const tabClass = (active) =>
    `rounded-lg px-4 py-2 text-sm font-medium ${active ? 'bg-blue-600 text-white' : 'bg-white text-slate-700 hover:bg-slate-50'}`

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold text-slate-800">Billing</h1>

      {showSummary && summary && (
        <div className="grid gap-3 sm:grid-cols-3">
          <div className="rounded-2xl bg-white p-4 shadow-sm">
            <p className="text-xs uppercase tracking-wide text-slate-500">Collected today</p>
            <p className="mt-1 text-2xl font-semibold text-slate-800">{CURRENCY} {money(summary.collected)}</p>
            <p className="mt-1 text-xs text-slate-500">
              {summary.paymentCount} payment{summary.paymentCount === 1 ? '' : 's'}
            </p>
          </div>
          <div className="rounded-2xl bg-white p-4 shadow-sm">
            <p className="text-xs uppercase tracking-wide text-slate-500">By method</p>
            <ul className="mt-1 space-y-0.5 text-sm text-slate-700">
              {Object.entries(summary.byMethod).map(([m, v]) => (
                <li key={m} className="flex justify-between">
                  <span>{PAYMENT_METHODS[m]}</span><span>{money(v)}</span>
                </li>
              ))}
            </ul>
          </div>
          <div className={`rounded-2xl p-4 shadow-sm ${Number(summary.outstanding) > 0 ? 'bg-amber-50' : 'bg-white'}`}>
            <p className="text-xs uppercase tracking-wide text-slate-500">Outstanding balance</p>
            <p className="mt-1 text-2xl font-semibold text-slate-800">{CURRENCY} {money(summary.outstanding)}</p>
            <p className="mt-1 text-xs text-slate-500">Unpaid and partially paid invoices</p>
          </div>
        </div>
      )}

      {isCashier && (
        <div className="flex gap-2">
          <button className={tabClass(tab === 'invoices')} onClick={() => setTab('invoices')}>Invoices</button>
          <button className={tabClass(tab === 'toBill')} onClick={() => setTab('toBill')}>Ready to bill</button>
        </div>
      )}

      {tab === 'invoices' && (
        <>
          <div className="flex flex-wrap items-center gap-3">
            <div className="relative w-full max-w-sm">
              <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
              <input value={query} onChange={(e) => setQuery(e.target.value)}
                placeholder="Search by invoice no, patient name, MRN..." className={`${inputClass} pl-9`} />
            </div>
            <select value={filter} onChange={(e) => { setFilter(e.target.value); setPage(0) }}
              className={`${inputClass} max-w-[13rem]`}>
              <option value="UNPAID_ALL">Unpaid and partial</option>
              <option value="PAID">Paid</option>
              <option value="VOID">Void</option>
              <option value="">All</option>
            </select>
          </div>

          <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
            <table className="min-w-full text-sm">
              <thead className="bg-slate-50 text-left text-slate-600">
                <tr>
                  <th className="px-4 py-3">Invoice</th>
                  <th className="px-4 py-3">Patient</th>
                  <th className="px-4 py-3">Date</th>
                  <th className="px-4 py-3 text-right">Total</th>
                  <th className="px-4 py-3 text-right">Paid</th>
                  <th className="px-4 py-3 text-right">Balance</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {loading && <tr><td colSpan="7" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
                {!loading && data.content.length === 0 && (
                  <tr><td colSpan="7" className="px-4 py-6 text-center text-slate-500">No invoices found</td></tr>
                )}
                {!loading && data.content.map((i) => (
                  <tr key={i.id} className="cursor-pointer hover:bg-slate-50"
                    onClick={() => navigate(`/billing/invoices/${i.id}`)}>
                    <td className="px-4 py-3 font-mono text-xs text-slate-800">{i.invoiceNo}</td>
                    <td className="px-4 py-3">
                      <span className="font-medium text-slate-800">{i.patientName}</span>
                      <span className="ml-2 font-mono text-xs text-slate-500">{i.patientMrn}</span>
                    </td>
                    <td className="whitespace-nowrap px-4 py-3">{dateOf(i.createdAt)} {timeOf(i.createdAt)}</td>
                    <td className="px-4 py-3 text-right">{money(i.total)}</td>
                    <td className="px-4 py-3 text-right">{money(i.amountPaid)}</td>
                    <td className="px-4 py-3 text-right font-medium">{money(i.balance)}</td>
                    <td className="px-4 py-3">
                      <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${INVOICE_STATUS[i.status].cls}`}>
                        {INVOICE_STATUS[i.status].label}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="flex items-center justify-between text-sm text-slate-600">
            <span>{data.totalElements} invoice{data.totalElements === 1 ? '' : 's'}</span>
            <div className="flex items-center gap-2">
              <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}>
                <ChevronLeft size={16} /> Prev
              </button>
              <span>Page {data.totalPages === 0 ? 0 : page + 1} of {data.totalPages}</span>
              <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>
                Next <ChevronRight size={16} />
              </button>
            </div>
          </div>
        </>
      )}

      {tab === 'toBill' && (
        <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
          <table className="min-w-full text-sm">
            <thead className="bg-slate-50 text-left text-slate-600">
              <tr>
                <th className="px-4 py-3">Visit</th>
                <th className="px-4 py-3">Patient</th>
                <th className="px-4 py-3">Doctor</th>
                <th className="px-4 py-3">Consultation</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loadingBill && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
              {!loadingBill && toBill.length === 0 && (
                <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">
                  Every consultation has an invoice.
                </td></tr>
              )}
              {!loadingBill && toBill.map((r) => (
                <tr key={r.encounterId} className="hover:bg-slate-50">
                  <td className="whitespace-nowrap px-4 py-3">{dateOf(r.visitDate)} {timeOf(r.visitDate)}</td>
                  <td className="px-4 py-3">
                    <Link to={`/patients/${r.patientId}`} className="font-medium text-blue-700 hover:underline">
                      {r.patientName}
                    </Link>
                    <span className="ml-2 font-mono text-xs text-slate-500">{r.patientMrn}</span>
                  </td>
                  <td className="px-4 py-3">{r.doctorName}</td>
                  <td className="px-4 py-3">
                    <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                      r.encounterStatus === 'COMPLETED' ? 'bg-green-100 text-green-700' : 'bg-amber-100 text-amber-700'}`}>
                      {r.encounterStatus === 'COMPLETED' ? 'Completed' : 'In progress'}
                    </span>
                  </td>
                  <td className="px-4 py-3 text-right">
                    <button disabled={creating === r.encounterId} onClick={() => createInvoice(r)}
                      className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-60">
                      <FilePlus size={14} /> {creating === r.encounterId ? 'Creating...' : 'Create invoice'}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
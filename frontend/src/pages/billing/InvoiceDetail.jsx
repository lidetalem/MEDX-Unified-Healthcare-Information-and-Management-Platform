import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Ban, Banknote, Plus, Printer, RefreshCw, Trash2 } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { CURRENCY, INVOICE_STATUS, ITEM_TYPE, PAYMENT_METHODS, money } from '../../utils/billing'
import { dateOf, timeOf } from '../../utils/dates'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

export default function InvoiceDetail() {
  const { id } = useParams()
  const { user } = useAuth()
  const navigate = useNavigate()
  const isCashier = user.role === 'CASHIER'
  const isAdmin = user.role === 'INSTITUTION_ADMIN'

  const [inv, setInv] = useState(null)
  const [busy, setBusy] = useState(false)

  const [payOpen, setPayOpen] = useState(false)
  const [pay, setPay] = useState({ amount: '', method: 'CASH', reference: '' })

  const [addOpen, setAddOpen] = useState(false)
  const [services, setServices] = useState([])
  const [add, setAdd] = useState({ serviceId: '', quantity: 1 })

  const [voidOpen, setVoidOpen] = useState(false)
  const [voidReason, setVoidReason] = useState('')

  useEffect(() => {
    api.get(`/billing/invoices/${id}`)
      .then(({ data }) => setInv(data))
      .catch((err) => {
        toast.error(getErrorMessage(err, 'Invoice not found'))
        navigate('/billing', { replace: true })
      })
  }, [id])

  if (!inv) return <p className="text-slate-500">Loading...</p>

  const isVoid = inv.status === 'VOID'
  const balance = Number(inv.balance)

  // Runs a command that returns the updated invoice
  const run = async (fn, successMessage) => {
    setBusy(true)
    try {
      const { data } = await fn()
      setInv(data)
      if (successMessage) toast.success(successMessage)
      return true
    } catch (err) {
      toast.error(getErrorMessage(err))
      return false
    } finally {
      setBusy(false)
    }
  }

  const openPay = () => {
    setPay({ amount: String(inv.balance), method: 'CASH', reference: '' })
    setPayOpen(true)
  }

  const submitPay = async (e) => {
    e.preventDefault()
    const ok = await run(
      () => api.post(`/billing/invoices/${id}/payments`, {
        amount: Number(pay.amount), method: pay.method, reference: pay.reference,
      }),
      'Payment recorded')
    if (ok) setPayOpen(false)
  }

  const openAdd = () => {
    setAdd({ serviceId: '', quantity: 1 })
    api.get('/billing/services').then((r) => setServices(r.data)).catch(() => setServices([]))
    setAddOpen(true)
  }

  const submitAdd = async (e) => {
    e.preventDefault()
    const ok = await run(
      () => api.post(`/billing/invoices/${id}/items`, {
        serviceId: Number(add.serviceId), quantity: Number(add.quantity),
      }),
      'Service added')
    if (ok) setAddOpen(false)
  }

  const submitVoid = async (e) => {
    e.preventDefault()
    const ok = await run(
      () => api.post(`/billing/invoices/${id}/void`, { reason: voidReason }),
      'Invoice voided')
    if (ok) setVoidOpen(false)
  }

  const removeItem = (item) => {
    if (!window.confirm(`Remove "${item.description}" from this invoice?`)) return
    run(() => api.delete(`/billing/invoices/${id}/items/${item.id}`), 'Line removed')
  }

  return (
    <div className="mx-auto max-w-4xl space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2 print:hidden">
        <Link to="/billing" className="text-sm text-slate-600 hover:text-slate-900">&larr; Back to billing</Link>
        <div className="flex flex-wrap gap-2">
          <button className={btnGhost} onClick={() => window.print()}><Printer size={16} /> Print</button>
          {isCashier && !isVoid && (
            <>
              <button className={btnGhost} disabled={busy}
                onClick={() => run(() => api.post(`/billing/invoices/${id}/sync`), 'Charges refreshed')}>
                <RefreshCw size={16} /> Refresh charges
              </button>
              <button className={btnGhost} onClick={openAdd}><Plus size={16} /> Add service</button>
              {balance > 0 && (
                <button className={btnPrimary} onClick={openPay}><Banknote size={16} /> Take payment</button>
              )}
            </>
          )}
          {isAdmin && !isVoid && Number(inv.amountPaid) === 0 && (
            <button onClick={() => { setVoidReason(''); setVoidOpen(true) }}
              className="inline-flex items-center gap-2 rounded-lg border border-red-300 bg-white px-4 py-2 text-sm font-medium text-red-700 hover:bg-red-50">
              <Ban size={16} /> Void invoice
            </button>
          )}
        </div>
      </div>

      <div className="rounded-2xl bg-white p-6 shadow-sm print:shadow-none">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">
              {user.institutionName || 'Invoice'}
            </p>
            <h1 className="text-2xl font-semibold text-slate-800">Invoice {inv.invoiceNo}</h1>
            <p className="mt-1 text-sm text-slate-500">
              Issued {dateOf(inv.createdAt)} {timeOf(inv.createdAt)}
              {inv.createdByName && <> by {inv.createdByName}</>}
            </p>
          </div>
          <span className={`rounded-full px-3 py-1 text-xs font-medium ${INVOICE_STATUS[inv.status].cls}`}>
            {INVOICE_STATUS[inv.status].label}
          </span>
        </div>

        <div className="mt-5 grid gap-4 text-sm sm:grid-cols-3">
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">Patient</p>
            <p className="mt-0.5 font-medium text-slate-800">{inv.patientName}</p>
            <p className="font-mono text-xs text-slate-500">{inv.patientMrn}</p>
          </div>
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">Doctor</p>
            <p className="mt-0.5 text-slate-800">{inv.doctorName || '-'}</p>
          </div>
          <div>
            <p className="text-xs uppercase tracking-wide text-slate-500">Visit</p>
            <p className="mt-0.5 text-slate-800">
              {inv.visitDate ? `${dateOf(inv.visitDate)} ${timeOf(inv.visitDate)}` : '-'}
            </p>
          </div>
        </div>

        {isVoid && (
          <p className="mt-4 rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-700">
            Void on {dateOf(inv.voidedAt)}: {inv.voidReason}
          </p>
        )}

        <div className="mt-6 overflow-x-auto">
          <table className="min-w-full text-sm">
            <thead className="border-b border-slate-200 text-left text-xs uppercase tracking-wide text-slate-500">
              <tr>
                <th className="py-2 pr-4">Description</th>
                <th className="py-2 pr-4">Type</th>
                <th className="py-2 pr-4 text-right">Qty</th>
                <th className="py-2 pr-4 text-right">Unit price</th>
                <th className="py-2 text-right">Total</th>
                <th className="w-10 print:hidden" />
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {inv.items.length === 0 && (
                <tr><td colSpan="6" className="py-4 text-center text-slate-500">
                  No charges yet. Add a service or refresh the charges.
                </td></tr>
              )}
              {inv.items.map((it) => (
                <tr key={it.id}>
                  <td className="py-2 pr-4 text-slate-800">{it.description}</td>
                  <td className="py-2 pr-4">
                    <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${ITEM_TYPE[it.itemType].cls}`}>
                      {ITEM_TYPE[it.itemType].label}
                    </span>
                  </td>
                  <td className="py-2 pr-4 text-right">{it.quantity}</td>
                  <td className="py-2 pr-4 text-right">{money(it.unitPrice)}</td>
                  <td className="py-2 text-right font-medium">{money(it.lineTotal)}</td>
                  <td className="py-2 text-right print:hidden">
                    {isCashier && !isVoid && it.removable && (
                      <button title="Remove line" onClick={() => removeItem(it)}
                        className="rounded p-1.5 text-red-600 hover:bg-red-50">
                        <Trash2 size={15} />
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="mt-4 ml-auto w-full max-w-xs space-y-1 text-sm">
          <div className="flex justify-between"><span className="text-slate-600">Total</span>
            <span className="font-medium">{CURRENCY} {money(inv.total)}</span></div>
          <div className="flex justify-between"><span className="text-slate-600">Paid</span>
            <span>{CURRENCY} {money(inv.amountPaid)}</span></div>
          <div className="flex justify-between border-t border-slate-200 pt-1 text-base">
            <span className="font-semibold text-slate-800">Balance</span>
            <span className="font-semibold text-slate-800">{CURRENCY} {money(inv.balance)}</span></div>
        </div>
      </div>

      <div className="rounded-2xl bg-white p-6 shadow-sm print:shadow-none">
        <h2 className="text-sm font-semibold text-slate-800">Payments and receipts</h2>
        {inv.payments.length === 0 ? (
          <p className="mt-3 text-sm text-slate-500">No payments received yet.</p>
        ) : (
          <table className="mt-3 min-w-full text-sm">
            <thead className="text-left text-xs uppercase tracking-wide text-slate-500">
              <tr>
                <th className="py-2 pr-4">Receipt</th>
                <th className="py-2 pr-4">Date</th>
                <th className="py-2 pr-4">Method</th>
                <th className="py-2 pr-4">Reference</th>
                <th className="py-2 pr-4">Received by</th>
                <th className="py-2 text-right">Amount</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {inv.payments.map((p) => (
                <tr key={p.id}>
                  <td className="py-2 pr-4 font-mono text-xs">{p.receiptNo}</td>
                  <td className="whitespace-nowrap py-2 pr-4">{dateOf(p.paidAt)} {timeOf(p.paidAt)}</td>
                  <td className="py-2 pr-4">{PAYMENT_METHODS[p.method]}</td>
                  <td className="py-2 pr-4">{p.reference || '-'}</td>
                  <td className="py-2 pr-4">{p.receivedByName || '-'}</td>
                  <td className="py-2 text-right font-medium">{money(p.amount)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {/* Take payment */}
      <Modal open={payOpen} onClose={() => setPayOpen(false)} title="Take payment">
        <form onSubmit={submitPay} className="space-y-4">
          <p className="text-sm text-slate-600">
            Outstanding balance: <span className="font-semibold">{CURRENCY} {money(inv.balance)}</span>
          </p>
          <div>
            <label className={labelClass}>Amount *</label>
            <input type="number" step="0.01" min="0.01" max={inv.balance} value={pay.amount}
              onChange={(e) => setPay({ ...pay, amount: e.target.value })} className={inputClass} required />
          </div>
          <div>
            <label className={labelClass}>Method *</label>
            <select value={pay.method} onChange={(e) => setPay({ ...pay, method: e.target.value })} className={inputClass}>
              {Object.entries(PAYMENT_METHODS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
            </select>
          </div>
          {pay.method !== 'CASH' && (
            <div>
              <label className={labelClass}>Transaction reference *</label>
              <input value={pay.reference} onChange={(e) => setPay({ ...pay, reference: e.target.value })}
                maxLength={100} className={inputClass} required />
            </div>
          )}
          <div className="flex justify-end gap-2">
            <button type="button" className={btnGhost} onClick={() => setPayOpen(false)}>Cancel</button>
            <button type="submit" disabled={busy} className={btnPrimary}>
              {busy ? 'Saving...' : 'Record payment'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Add service */}
      <Modal open={addOpen} onClose={() => setAddOpen(false)} title="Add service">
        <form onSubmit={submitAdd} className="space-y-4">
          <div>
            <label className={labelClass}>Service *</label>
            <select value={add.serviceId} onChange={(e) => setAdd({ ...add, serviceId: e.target.value })}
              className={inputClass} required>
              <option value="">Select service</option>
              {services.map((s) => <option key={s.id} value={s.id}>{s.name} ({money(s.price)})</option>)}
            </select>
            {services.length === 0 && (
              <p className="mt-1 text-xs text-slate-500">No services yet. Ask the administrator to add them.</p>
            )}
          </div>
          <div>
            <label className={labelClass}>Quantity *</label>
            <input type="number" min="1" max="100" value={add.quantity}
              onChange={(e) => setAdd({ ...add, quantity: e.target.value })} className={inputClass} required />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" className={btnGhost} onClick={() => setAddOpen(false)}>Cancel</button>
            <button type="submit" disabled={busy} className={btnPrimary}>{busy ? 'Adding...' : 'Add'}</button>
          </div>
        </form>
      </Modal>

      {/* Void */}
      <Modal open={voidOpen} onClose={() => setVoidOpen(false)} title="Void invoice">
        <form onSubmit={submitVoid} className="space-y-4">
          <p className="text-sm text-slate-600">
            Voiding {inv.invoiceNo} cancels the invoice. The consultation can then be billed again.
            This cannot be undone.
          </p>
          <div>
            <label className={labelClass}>Reason *</label>
            <input value={voidReason} onChange={(e) => setVoidReason(e.target.value)}
              maxLength={200} className={inputClass} required />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" className={btnGhost} onClick={() => setVoidOpen(false)}>Keep invoice</button>
            <button type="submit" disabled={busy}
              className="inline-flex items-center gap-2 rounded-lg bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700 disabled:opacity-60">
              {busy ? 'Voiding...' : 'Void invoice'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  )
}
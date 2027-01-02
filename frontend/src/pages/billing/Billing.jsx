import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import toast from 'react-hot-toast'
import { Banknote, ChevronLeft, ChevronRight, FilePlus2, Printer, Receipt } from 'lucide-react'
import api from '../../api/axiosClient'
import { useAuth } from '../../context/AuthContext'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { APPROVAL_TYPES, INVOICE_STATUS, PAYMENT_METHODS } from '../../utils/status'
import { dateTime, money } from '../../utils/format'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'
import PaymentStatus from '../../components/PaymentStatus'

const esc = (s) => String(s ?? '').replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]))

function printReceipt(r, tr) {
  const rows = r.items.map((i) =>
    `<tr><td>${esc(i.description)}</td><td style="text-align:right">${i.quantity}</td><td style="text-align:right">${money(i.lineTotal)}</td></tr>`).join('')
  const win = window.open('', '_blank', 'width=480,height=720')
  if (!win) { toast.error(tr('Allow pop-ups to print the receipt')); return }
  win.document.write(`<html><head><title>${esc(r.receiptNo)}</title>
    <style>body{font-family:Arial,sans-serif;font-size:13px;padding:24px;color:#111}h1{font-size:18px;margin:0}
    table{width:100%;border-collapse:collapse;margin-top:12px}td,th{padding:4px 0;border-bottom:1px solid #ddd;text-align:left}
    .r{display:flex;justify-content:space-between;margin-top:6px}</style></head><body>
    <h1>${esc(r.institutionName)}</h1><p>${tr('Payment receipt')} ${esc(r.receiptNo)}<br/>${esc(r.paidAt.replace('T', ' ').slice(0, 16))}</p>
    <p>${tr('Patient:')} <b>${esc(r.patientName)}</b> (${esc(r.patientMrn)})<br/>${tr('Invoice:')} ${esc(r.invoiceNo)}</p>
    <table><tr><th>${tr('Item')}</th><th style="text-align:right">${tr('Qty')}</th><th style="text-align:right">${tr('Amount')}</th></tr>${rows}</table>
    <div class="r"><span>${tr('Invoice total')}</span><b>${money(r.invoiceTotal)}</b></div>
    <div class="r"><span>${tr('This payment')} (${esc(tr(PAYMENT_METHODS[r.method]))})</span><b>${money(r.amount)}</b></div>
    <div class="r"><span>${tr('Paid to date')}</span><span>${money(r.paidToDate)}</span></div>
    <div class="r"><span>${tr('Balance')}</span><span>${money(r.balance)}</span></div>
    <p style="margin-top:24px">${tr('Received by')} ${esc(r.receivedByName)}</p>
    <script>window.onload=function(){window.print()}</script></body></html>`)
  win.document.close()
}

const HISTORY = {
  PAYMENT: 'Payment recorded', AUTHORIZED: 'Approval recorded', REVOKED: 'Approval revoked',
  RELEASED: 'Service provided', CANCELLED: 'Cancelled',
}

function InvoiceModal({ invoiceId, onClose, onChanged }) {
  const { tr } = useI18n()
  const { user } = useAuth()
  const isCashier = user.role === 'CASHIER'
  const [inv, setInv] = useState(null)
  const [pay, setPay] = useState({ amount: '', method: 'CASH', reference: '' })
  const [charge, setCharge] = useState({ description: '', quantity: 1, unitPrice: '' })
  const [saving, setSaving] = useState(false)
  const [history, setHistory] = useState([])

  const load = () =>
    api.get(`/billing/invoices/${invoiceId}`).then(({ data }) => {
      setInv(data)
      setPay((p) => ({ ...p, amount: data.balance > 0 ? String(data.balance) : '' }))
      api.get(`/clearance/invoices/${invoiceId}/history`).then((r) => setHistory(r.data)).catch(() => setHistory([]))
    }).catch((err) => toast.error(getErrorMessage(err)))

  useEffect(() => { if (invoiceId) { setInv(null); load() } }, [invoiceId])

  const run = async (fn, okMsg) => {
    setSaving(true)
    try {
      const res = await fn()
      toast.success(okMsg)
      await load()
      onChanged()
      return res
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  const receipt = async (paymentId) => {
    try {
      const { data } = await api.get(`/billing/payments/${paymentId}/receipt`)
      const p = inv.payments.find((x) => x.id === paymentId)
      printReceipt({ ...data, method: p.method }, tr)
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  const live = inv && inv.status !== 'PAID' && inv.status !== 'VOID'

  return (
    <Modal open={!!invoiceId} onClose={onClose} title={inv ? tr('Invoice {invoiceNo}', { invoiceNo: inv.invoiceNo }) : tr('Invoice')} wide>
      {!inv ? <p className="text-sm text-slate-500">{tr('Loading...')}</p> : (
        <div className="space-y-5 text-sm">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <Link to={`/patients/${inv.patientId}`} className="font-medium text-blue-700 hover:underline">{inv.patientName}</Link>
              <span className="ml-2 font-mono text-xs text-slate-500">{inv.patientMrn}</span>
              <p className="text-xs text-slate-500">{tr('{value} by {createdByName}', { value: dateTime(inv.createdAt), createdByName: inv.createdByName })}</p>
            </div>
            <span className={`rounded-full px-2.5 py-1 text-xs font-medium ${INVOICE_STATUS[inv.status].cls}`}>{tr(INVOICE_STATUS[inv.status].label)}</span>
          </div>

          <table className="min-w-full">
            <thead className="text-left text-xs uppercase text-slate-500">
              <tr><th className="py-1">{tr('Item')}</th><th className="py-1 text-right">{tr('Qty')}</th><th className="py-1 text-right">{tr('Price')}</th><th className="py-1 text-right">{tr('Total')}</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {inv.items.map((i) => (
                <tr key={i.id}>
                  <td className="py-2">{i.description}
                    {inv.status !== 'VOID' && (
                      <span className="block">
                        <PaymentStatus onChanged={() => { load(); onChanged() }} charge={{ itemId: i.id, description: i.description,
                          amount: i.lineTotal, status: i.paymentStatus, authType: i.authType, authReason: i.authReason }} />
                      </span>
                    )}
                  </td>
                  <td className="py-2 text-right">{i.quantity}</td>
                  <td className="py-2 text-right">{money(i.unitPrice)}</td>
                  <td className="py-2 text-right">{money(i.lineTotal)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr><td colSpan="3" className="pt-2 text-right text-slate-600">{tr('Total')}</td><td className="pt-2 text-right font-semibold">{money(inv.total)}</td></tr>
              <tr><td colSpan="3" className="text-right text-slate-600">{tr('Paid')}</td><td className="text-right">{money(inv.paid)}</td></tr>
              <tr><td colSpan="3" className="text-right text-slate-600">{tr('Balance')}</td><td className="text-right font-semibold">{money(inv.balance)}</td></tr>
            </tfoot>
          </table>

          {inv.payments.length > 0 && (
            <div>
              <h3 className="mb-1 text-xs font-semibold uppercase text-slate-500">{tr('Payments')}</h3>
              <ul className="divide-y divide-slate-100">
                {inv.payments.map((p) => (
                  <li key={p.id} className="flex items-center justify-between py-2">
                    <span>{p.receiptNo} - {money(p.amount)} ({tr(PAYMENT_METHODS[p.method])}{p.reference ? `, ${p.reference}` : ''})
                      <span className="block text-xs text-slate-500">{tr('{value} by {receivedByName}', { value: dateTime(p.paidAt), receivedByName: p.receivedByName })}</span></span>
                    <button onClick={() => receipt(p.id)} className={btnGhost}><Printer size={15} />{' '}{tr('Receipt')}</button>
                  </li>
                ))}
              </ul>
            </div>
          )}

          {isCashier && live && (
            <>
              <form onSubmit={(e) => { e.preventDefault(); run(() => api.post(`/billing/invoices/${inv.id}/payments`, { ...pay, amount: Number(pay.amount) }), tr('Payment recorded')) }}
                className="space-y-3 rounded-xl bg-slate-50 p-4">
                <h3 className="text-xs font-semibold uppercase text-slate-500">{tr('Record payment')}</h3>
                <div className="grid gap-3 sm:grid-cols-3">
                  <div><label className={labelClass}>{tr('Amount *')}</label>
                    <input type="number" min="0.01" step="0.01" value={pay.amount} onChange={(e) => setPay({ ...pay, amount: e.target.value })} className={inputClass} required /></div>
                  <div><label className={labelClass}>{tr('Method')}</label>
                    <select value={pay.method} onChange={(e) => setPay({ ...pay, method: e.target.value })} className={inputClass}>
                      {Object.entries(PAYMENT_METHODS).map(([k, v]) => <option key={k} value={k}>{tr(v)}</option>)}
                    </select></div>
                  <div><label className={labelClass}>{tr('Reference')}</label>
                    <input value={pay.reference} onChange={(e) => setPay({ ...pay, reference: e.target.value })} className={inputClass} maxLength={80} /></div>
                </div>
                <button type="submit" disabled={saving} className={btnPrimary}><Banknote size={16} />{' '}{tr('Record payment')}</button>
              </form>

              <form onSubmit={(e) => { e.preventDefault(); run(() => api.post(`/billing/invoices/${inv.id}/items`, { ...charge, quantity: Number(charge.quantity), unitPrice: Number(charge.unitPrice) }), tr('Charge added')).then(() => setCharge({ description: '', quantity: 1, unitPrice: '' })) }}
                className="space-y-3 rounded-xl bg-slate-50 p-4">
                <h3 className="text-xs font-semibold uppercase text-slate-500">{tr('Add a charge')}</h3>
                <div className="grid gap-3 sm:grid-cols-4">
                  <div className="sm:col-span-2"><input placeholder={tr('Description')} value={charge.description} onChange={(e) => setCharge({ ...charge, description: e.target.value })} className={inputClass} maxLength={200} required /></div>
                  <input type="number" min="1" value={charge.quantity} onChange={(e) => setCharge({ ...charge, quantity: e.target.value })} className={inputClass} required />
                  <input type="number" min="0.01" step="0.01" placeholder={tr('Price')} value={charge.unitPrice} onChange={(e) => setCharge({ ...charge, unitPrice: e.target.value })} className={inputClass} required />
                </div>
                <button type="submit" disabled={saving} className={btnGhost}>{tr('Add charge')}</button>
              </form>

              {inv.status === 'UNPAID' && (
                <button className="text-xs text-red-600 hover:underline"
                  onClick={() => window.confirm(tr('Void this invoice? The visit goes back to unbilled.')) &&
                    run(() => api.post(`/billing/invoices/${inv.id}/void`, { reason: 'Voided by cashier' }), tr('Invoice voided'))}>{tr('Void invoice')}</button>
              )}
            </>
          )}
          {inv.balance < 0 && <p className="rounded-lg bg-amber-50 px-3 py-2 text-amber-800">{tr('Refund due to the patient: {amount}', { amount: money(-inv.balance) })}</p>}

          {history.length > 0 && (
            <div>
              <h3 className="mb-1 text-xs font-semibold uppercase text-slate-500">{tr('Payment and approval history')}</h3>
              <ul className="divide-y divide-slate-100 text-xs">
                {history.map((h) => (
                  <li key={h.id} className="py-2">
                    <span className="font-medium text-slate-800">{tr(HISTORY[h.action])}</span>
                    {h.basis && h.basis !== 'PAID' && ` · ${tr(APPROVAL_TYPES[h.basis])}`}
                    {h.description && ` · ${h.description}`}
                    <span className="block text-slate-500">{dateTime(h.at)} · {h.staffName} · {h.reason}</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {inv.status === 'VOID' && inv.voidReason && <p className="text-xs text-slate-500">{tr('Void reason: {voidReason}', { voidReason: inv.voidReason })}</p>}
        </div>
      )}
    </Modal>
  )
}

export default function Billing() {
  const { tr } = useI18n()
  const { user } = useAuth()
  const isCashier = user.role === 'CASHIER'
  const [tab, setTab] = useState(isCashier ? 'READY' : 'INVOICES')
  const [unbilled, setUnbilled] = useState([])
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [openId, setOpenId] = useState(null)

  const loadUnbilled = () => api.get('/billing/unbilled').then((r) => setUnbilled(r.data)).catch(() => {})
  const loadInvoices = () =>
    api.get('/billing/invoices', { params: { status: status || undefined, page, size: 15 } })
      .then((r) => setData(r.data)).catch((err) => toast.error(getErrorMessage(err)))

  useEffect(() => { loadUnbilled() }, [])
  useEffect(() => { loadInvoices() }, [status, page])

  const generate = async (encounterId) => {
    try {
      const { data } = await api.post('/billing/invoices', { encounterId })
      toast.success(tr('Invoice {invoiceNo} created', { invoiceNo: data.invoiceNo }))
      loadUnbilled()
      loadInvoices()
      setOpenId(data.id)
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  const [balances, setBalances] = useState([])
  const loadBalances = () => api.get('/clearance/balances').then((r) => setBalances(r.data)).catch(() => {})
  useEffect(() => { if (tab === 'BALANCES') loadBalances() }, [tab])

  const refresh = () => { loadUnbilled(); loadInvoices(); loadBalances() }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Billing')}</h1>
        <div className="flex gap-2 text-sm">
          {[['READY', tr('Ready to bill ({count})', { count: unbilled.length })], ['INVOICES', 'Invoices'], ['BALANCES', 'Outstanding balances']].map(([v, l]) => (
            <button key={v} onClick={() => setTab(v)}
              className={`rounded-lg px-3 py-1.5 ${tab === v ? 'bg-blue-600 text-white' : 'bg-white text-slate-700 shadow-sm'}`}>{tr(l)}</button>
          ))}
        </div>
      </div>

      {tab === 'READY' && (
        <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
          <table className="min-w-full text-sm">
            <thead className="bg-slate-50 text-left text-slate-600">
              <tr><th className="px-4 py-3">{tr('Finished')}</th><th className="px-4 py-3">{tr('Patient')}</th><th className="px-4 py-3">{tr('Doctor')}</th><th className="px-4 py-3 text-right">{tr('Action')}</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {unbilled.length === 0 && <tr><td colSpan="4" className="px-4 py-6 text-center text-slate-500">{tr('Nothing waiting to be billed')}</td></tr>}
              {unbilled.map((u) => (
                <tr key={u.encounterId} className="hover:bg-slate-50">
                  <td className="px-4 py-3">{dateTime(u.completedAt)}</td>
                  <td className="px-4 py-3"><span className="font-medium text-slate-800">{u.patientName}</span><span className="ml-2 font-mono text-xs text-slate-500">{u.patientMrn}</span></td>
                  <td className="px-4 py-3">{u.doctorName}</td>
                  <td className="px-4 py-3 text-right">
                    {isCashier && <button onClick={() => generate(u.encounterId)} className={btnPrimary}><FilePlus2 size={16} />{' '}{tr('Create invoice')}</button>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'BALANCES' && (
        <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
          <table className="min-w-full text-sm">
            <thead className="bg-slate-50 text-left text-slate-600">
              <tr><th className="px-4 py-3">{tr('Patient')}</th><th className="px-4 py-3">{tr('Open invoices')}</th><th className="px-4 py-3 text-right">{tr('Balance')}</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {balances.length === 0 && <tr><td colSpan="3" className="px-4 py-6 text-center text-slate-500">{tr('No outstanding balances')}</td></tr>}
              {balances.map((b) => (
                <tr key={b.patientId} className="hover:bg-slate-50">
                  <td className="px-4 py-3"><Link to={`/patients/${b.patientId}`} className="font-medium text-blue-700 hover:underline">{b.patientName}</Link><span className="ml-2 font-mono text-xs text-slate-500">{b.patientMrn}</span></td>
                  <td className="px-4 py-3">{b.openInvoices}</td>
                  <td className="px-4 py-3 text-right font-semibold">{money(b.balance)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'INVOICES' && (
        <>
          <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }} className={`${inputClass} max-w-[12rem]`}>
            <option value="">{tr('All statuses')}</option>
            {Object.entries(INVOICE_STATUS).map(([k, v]) => <option key={k} value={k}>{tr(v.label)}</option>)}
          </select>
          <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
            <table className="min-w-full text-sm">
              <thead className="bg-slate-50 text-left text-slate-600">
                <tr><th className="px-4 py-3">{tr('Invoice')}</th><th className="px-4 py-3">{tr('Patient')}</th><th className="px-4 py-3">{tr('Total')}</th><th className="px-4 py-3">{tr('Balance')}</th><th className="px-4 py-3">{tr('Status')}</th><th className="px-4 py-3" /></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.content.length === 0 && <tr><td colSpan="6" className="px-4 py-6 text-center text-slate-500">{tr('No invoices found')}</td></tr>}
                {data.content.map((i) => (
                  <tr key={i.id} className="cursor-pointer hover:bg-slate-50" onClick={() => setOpenId(i.id)}>
                    <td className="px-4 py-3"><span className="font-mono text-xs">{i.invoiceNo}</span><span className="block text-xs text-slate-500">{dateTime(i.createdAt)}</span></td>
                    <td className="px-4 py-3">{i.patientName}</td>
                    <td className="px-4 py-3">{money(i.total)}</td>
                    <td className="px-4 py-3">{money(i.balance)}</td>
                    <td className="px-4 py-3"><span className={`rounded-full px-2 py-0.5 text-xs font-medium ${INVOICE_STATUS[i.status].cls}`}>{tr(INVOICE_STATUS[i.status].label)}</span></td>
                    <td className="px-4 py-3 text-right text-slate-400"><Receipt size={16} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="flex items-center justify-between text-sm text-slate-600">
            <span>{tr('{totalElements} invoice', { totalElements: data.totalElements })}{data.totalElements === 1 ? '' : tr('s')}</span>
            <div className="flex items-center gap-2">
              <button className={btnGhost} disabled={page === 0} onClick={() => setPage(page - 1)}><ChevronLeft size={16} />{' '}{tr('Prev')}</button>
              <span>{tr('Page')}{' '}{data.totalPages === 0 ? 0 : page + 1}{' '}{tr('of {totalPages}', { totalPages: data.totalPages })}</span>
              <button className={btnGhost} disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>{tr('Next')}{' '}<ChevronRight size={16} /></button>
            </div>
          </div>
        </>
      )}

      <InvoiceModal invoiceId={openId} onClose={() => setOpenId(null)} onChanged={refresh} />
    </div>
  )
}

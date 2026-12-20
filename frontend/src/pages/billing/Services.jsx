import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Pencil, Plus, Power } from 'lucide-react'
import api from '../../api/axiosClient'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { CURRENCY, money } from '../../utils/billing'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

const EMPTY = { name: '', price: '0', autoAdd: false }

export default function Services() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [modal, setModal] = useState({ open: false, editing: null })
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)

  const load = async () => {
    try {
      const { data } = await api.get('/billing/services', { params: { includeInactive: true } })
      setItems(data)
    } catch (err) {
      toast.error(getErrorMessage(err, 'Failed to load services'))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  const openCreate = () => { setForm(EMPTY); setModal({ open: true, editing: null }) }
  const openEdit = (s) => {
    setForm({ name: s.name, price: String(s.price), autoAdd: s.autoAdd })
    setModal({ open: true, editing: s })
  }
  const close = () => setModal({ open: false, editing: null })

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSaving(true)
    const payload = { name: form.name, price: Number(form.price || 0), autoAdd: form.autoAdd }
    try {
      if (modal.editing) {
        await api.put(`/billing/services/${modal.editing.id}`, payload)
        toast.success('Service updated')
      } else {
        await api.post('/billing/services', payload)
        toast.success('Service created')
      }
      close()
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  const toggleActive = async (s) => {
    try {
      await api.patch(`/billing/services/${s.id}/active`, null, { params: { value: !s.active } })
      toast.success(s.active ? 'Service deactivated' : 'Service activated')
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">Services and prices</h1>
        <button onClick={openCreate} className={btnPrimary}><Plus size={16} /> New service</button>
      </div>

      <p className="rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
        Services marked <span className="font-medium">Auto-add</span> (for example the consultation fee) are placed on every
        new invoice. Laboratory test and medicine prices are set in their own catalogs.
      </p>

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">Service</th>
              <th className="px-4 py-3 text-right">Price ({CURRENCY})</th>
              <th className="px-4 py-3">Auto-add</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
            {!loading && items.length === 0 && (
              <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">
                No services yet. Add "General consultation" and mark it Auto-add.
              </td></tr>
            )}
            {items.map((s) => (
              <tr key={s.id} className="hover:bg-slate-50">
                <td className="px-4 py-3 font-medium text-slate-800">{s.name}</td>
                <td className="px-4 py-3 text-right">{money(s.price)}</td>
                <td className="px-4 py-3">{s.autoAdd ? 'Yes' : '-'}</td>
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                    s.active ? 'bg-green-100 text-green-700' : 'bg-red-100 text-red-700'}`}>
                    {s.active ? 'Active' : 'Inactive'}
                  </span>
                </td>
                <td className="px-4 py-3">
                  <div className="flex justify-end gap-1">
                    <button onClick={() => openEdit(s)} title="Edit" className="rounded p-2 text-slate-600 hover:bg-slate-100">
                      <Pencil size={16} />
                    </button>
                    <button onClick={() => toggleActive(s)} title={s.active ? 'Deactivate' : 'Activate'}
                      className="rounded p-2 text-slate-600 hover:bg-slate-100">
                      <Power size={16} />
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <Modal open={modal.open} onClose={close} title={modal.editing ? 'Edit service' : 'New service'}>
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className={labelClass}>Name *</label>
            <input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })}
              maxLength={100} className={inputClass} placeholder="e.g. General consultation" required />
          </div>
          <div>
            <label className={labelClass}>Price ({CURRENCY}) *</label>
            <input type="number" step="0.01" min="0" value={form.price}
              onChange={(e) => setForm({ ...form, price: e.target.value })} className={inputClass} required />
          </div>
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" checked={form.autoAdd}
              onChange={(e) => setForm({ ...form, autoAdd: e.target.checked })} />
            Add automatically to every new invoice
          </label>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={close} className={btnGhost}>Cancel</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{saving ? 'Saving...' : 'Save'}</button>
          </div>
        </form>
      </Modal>
    </div>
  )
}
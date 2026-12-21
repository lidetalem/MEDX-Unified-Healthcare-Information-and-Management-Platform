import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Pencil, Plus, Power, Sparkles } from 'lucide-react'
import api from '../../api/axiosClient'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { MODALITY } from '../../utils/status'
import { money } from '../../utils/format'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

const EMPTY = { name: '', modality: 'XRAY', price: '' }

export default function RadiologyExams() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [modal, setModal] = useState({ open: false, editing: null })
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)

  const load = async () => {
    try {
      const { data } = await api.get('/radiology/exams', { params: { includeInactive: true } })
      setItems(data)
    } catch (err) {
      toast.error(getErrorMessage(err, 'Failed to load the catalog'))
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => { load() }, [])

  const close = () => setModal({ open: false, editing: null })
  const openCreate = () => { setForm(EMPTY); setModal({ open: true, editing: null }) }
  const openEdit = (x) => { setForm({ name: x.name, modality: x.modality, price: x.price }); setModal({ open: true, editing: x }) }

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      const body = { ...form, price: Number(form.price) }
      if (modal.editing) await api.put(`/radiology/exams/${modal.editing.id}`, body)
      else await api.post('/radiology/exams', body)
      toast.success('Saved')
      close()
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  const toggle = async (x) => {
    try {
      await api.patch(`/radiology/exams/${x.id}/active`, null, { params: { value: !x.active } })
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  const seed = async () => {
    try {
      const { data } = await api.post('/radiology/exams/seed-defaults')
      toast.success(`${data.added} examination${data.added === 1 ? '' : 's'} added. Set their prices.`)
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">Imaging catalog</h1>
        <div className="flex gap-2">
          <button onClick={seed} className={btnGhost}><Sparkles size={16} /> Add common exams</button>
          <button onClick={openCreate} className={btnPrimary}><Plus size={16} /> New exam</button>
        </div>
      </div>
      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr><th className="px-4 py-3">Name</th><th className="px-4 py-3">Type</th><th className="px-4 py-3">Price</th><th className="px-4 py-3">Status</th><th className="px-4 py-3 text-right">Actions</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
            {!loading && items.length === 0 && <tr><td colSpan="5" className="px-4 py-6 text-center text-slate-500">The catalog is empty</td></tr>}
            {items.map((x) => (
              <tr key={x.id} className="hover:bg-slate-50">
                <td className="px-4 py-3 font-medium text-slate-800">{x.name}</td>
                <td className="px-4 py-3">{MODALITY[x.modality]}</td>
                <td className="px-4 py-3">{money(x.price)}</td>
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${x.active ? 'bg-green-100 text-green-700' : 'bg-red-100 text-red-700'}`}>{x.active ? 'Active' : 'Inactive'}</span>
                </td>
                <td className="px-4 py-3">
                  <div className="flex justify-end gap-1">
                    <button onClick={() => openEdit(x)} title="Edit" className="rounded p-2 text-slate-600 hover:bg-slate-100"><Pencil size={16} /></button>
                    <button onClick={() => toggle(x)} title={x.active ? 'Deactivate' : 'Activate'} className="rounded p-2 text-slate-600 hover:bg-slate-100"><Power size={16} /></button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <Modal open={modal.open} onClose={close} title={modal.editing ? 'Edit examination' : 'New examination'}>
        <form onSubmit={submit} className="space-y-4">
          <div>
            <label className={labelClass}>Name *</label>
            <input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className={inputClass} maxLength={100} required />
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className={labelClass}>Type</label>
              <select value={form.modality} onChange={(e) => setForm({ ...form, modality: e.target.value })} className={inputClass}>
                {Object.entries(MODALITY).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
            </div>
            <div>
              <label className={labelClass}>Price (ETB) *</label>
              <input type="number" min="0" step="0.01" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} className={inputClass} required />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={close} className={btnGhost}>Cancel</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{saving ? 'Saving...' : 'Save'}</button>
          </div>
        </form>
      </Modal>
    </div>
  )
}

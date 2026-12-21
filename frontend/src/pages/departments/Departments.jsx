import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Pencil, Plus, Power } from 'lucide-react'
import api from '../../api/axiosClient'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

export default function Departments() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [modal, setModal] = useState({ open: false, editing: null })
  const [name, setName] = useState('')
  const [saving, setSaving] = useState(false)

  const load = async () => {
    try {
      const { data } = await api.get('/departments', { params: { includeInactive: true } })
      setItems(data)
    } catch (err) {
      toast.error(getErrorMessage(err, 'Failed to load departments'))
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => { load() }, [])

  const openCreate = () => { setName(''); setModal({ open: true, editing: null }) }
  const openEdit = (d) => { setName(d.name); setModal({ open: true, editing: d }) }
  const close = () => setModal({ open: false, editing: null })

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      if (modal.editing) await api.put(`/departments/${modal.editing.id}`, { name })
      else await api.post('/departments', { name })
      toast.success('Department saved')
      close()
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  const toggle = async (d) => {
    try {
      await api.patch(`/departments/${d.id}/active`, null, { params: { value: !d.active } })
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">Departments</h1>
        <button onClick={openCreate} className={btnPrimary}><Plus size={16} /> New department</button>
      </div>
      <p className="text-sm text-slate-500">
        Assign doctors to a department from the Users page. Reception uses departments to build the waiting lists.
      </p>
      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr><th className="px-4 py-3">Name</th><th className="px-4 py-3">Status</th><th className="px-4 py-3 text-right">Actions</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="3" className="px-4 py-6 text-center text-slate-500">Loading...</td></tr>}
            {!loading && items.length === 0 && <tr><td colSpan="3" className="px-4 py-6 text-center text-slate-500">No departments yet</td></tr>}
            {items.map((d) => (
              <tr key={d.id} className="hover:bg-slate-50">
                <td className="px-4 py-3 font-medium text-slate-800">{d.name}</td>
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${d.active ? 'bg-green-100 text-green-700' : 'bg-red-100 text-red-700'}`}>
                    {d.active ? 'Active' : 'Inactive'}
                  </span>
                </td>
                <td className="px-4 py-3">
                  <div className="flex justify-end gap-1">
                    <button onClick={() => openEdit(d)} title="Rename" className="rounded p-2 text-slate-600 hover:bg-slate-100"><Pencil size={16} /></button>
                    <button onClick={() => toggle(d)} title={d.active ? 'Deactivate' : 'Activate'} className="rounded p-2 text-slate-600 hover:bg-slate-100"><Power size={16} /></button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <Modal open={modal.open} onClose={close} title={modal.editing ? 'Rename department' : 'New department'}>
        <form onSubmit={submit} className="space-y-4">
          <div>
            <label className={labelClass}>Name *</label>
            <input value={name} onChange={(e) => setName(e.target.value)} className={inputClass} maxLength={100} required />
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

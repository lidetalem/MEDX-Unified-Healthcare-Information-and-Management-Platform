import { useI18n } from '../../i18n/useI18n'
import { useEffect, useState } from 'react'
import toast from 'react-hot-toast'
import { Pencil, Plus, Power, Search, Download, X } from 'lucide-react'
import api from '../../api/axiosClient'
import Modal from '../../components/Modal'
import { getErrorMessage } from '../../utils/errors'
import { FORMS, unitForForm } from '../../utils/pharmacy'
import { inputClass, labelClass, btnPrimary, btnGhost } from '../../utils/styles'

const EMPTY = { name: '', strength: '', form: 'TABLET', dispensingUnit: 'tablet', reorderLevel: '0', unitPrice: '0' }

export default function Medications() {
  const { tr } = useI18n()
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [modal, setModal] = useState({ open: false, editing: null })
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)
  const [commonOpen, setCommonOpen] = useState(false)
  const [commonItems, setCommonItems] = useState([])
  const [selectedCommon, setSelectedCommon] = useState([])
  const [commonSearch, setCommonSearch] = useState('')
  const [importing, setImporting] = useState(false)

  const load = async () => {
    try {
      const { data } = await api.get('/pharmacy/medications', { params: { includeInactive: true } })
      setItems(data)
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Failed to load medicines')))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  const filtered = items.filter((m) => m.label.toLowerCase().includes(search.trim().toLowerCase()))

  const openCommon = async () => {
    try {
      const { data } = await api.get('/common-medications')
      setCommonItems(data)
      setSelectedCommon([])
      setCommonSearch('')
      setCommonOpen(true)
    } catch (err) { toast.error(getErrorMessage(err, tr('Failed to load common medicines'))) }
  }

  const importCommon = async () => {
    if (!selectedCommon.length) return
    setImporting(true)
    try {
      const { data } = await api.post('/common-medications/import', { medicationIds: selectedCommon })
      toast.success(tr('Imported') + ' ' + data.imported + ' ' + tr('medicines') + '; ' + data.skipped + ' ' + tr('already existed or unavailable'))
      setCommonOpen(false)
      load()
    } catch (err) { toast.error(getErrorMessage(err)) }
    finally { setImporting(false) }
  }

  const openCreate = () => { setForm(EMPTY); setModal({ open: true, editing: null }) }
  const openEdit = (m) => {
    setForm({
      name: m.name, strength: m.strength || '', form: m.form, dispensingUnit: m.dispensingUnit,
      reorderLevel: String(m.reorderLevel), unitPrice: String(m.unitPrice),
    })
    setModal({ open: true, editing: m })
  }
  const close = () => setModal({ open: false, editing: null })

  const handleChange = (e) => setForm({ ...form, [e.target.name]: e.target.value })
  const handleForm = (e) => {
    const next = e.target.value
    // Suggest a unit when the previous unit was the default of the old form
    const keepUnit = form.dispensingUnit && form.dispensingUnit !== unitForForm(form.form)
    setForm({ ...form, form: next, dispensingUnit: keepUnit ? form.dispensingUnit : unitForForm(next) })
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSaving(true)
    const payload = {
      ...form,
      reorderLevel: Number(form.reorderLevel || 0),
      unitPrice: Number(form.unitPrice || 0),
    }
    try {
      if (modal.editing) {
        await api.put(`/pharmacy/medications/${modal.editing.id}`, payload)
        toast.success(tr('Medicine updated'))
      } else {
        await api.post('/pharmacy/medications', payload)
        toast.success(tr('Medicine created'))
      }
      close()
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  const toggleActive = async (m) => {
    try {
      await api.patch(`/pharmacy/medications/${m.id}/active`, null, { params: { value: !m.active } })
      toast.success(m.active ? tr('Medicine deactivated') : tr('Medicine activated'))
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold text-slate-800">{tr('Medicines')}</h1>
        <div className="flex flex-wrap gap-2"><button onClick={openCommon} className={btnGhost}><Download size={16} />{' '}{tr('Import common medicines')}</button><button onClick={openCreate} className={btnPrimary}><Plus size={16} />{' '}{tr('New medicine')}</button></div>
      </div>

      <div className="relative max-w-sm">
        <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
        <input value={search} onChange={(e) => setSearch(e.target.value)}
          placeholder={tr('Search medicines...')} className={`${inputClass} pl-9`} />
      </div>

      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-left text-slate-600">
            <tr>
              <th className="px-4 py-3">{tr('Medicine')}</th>
              <th className="px-4 py-3">{tr('Unit')}</th>
              <th className="px-4 py-3">{tr('In stock')}</th>
              <th className="px-4 py-3">{tr('Reorder level')}</th>
              <th className="px-4 py-3">{tr('Price')}</th>
              <th className="px-4 py-3">{tr('Status')}</th>
              <th className="px-4 py-3 text-right">{tr('Actions')}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && <tr><td colSpan="7" className="px-4 py-6 text-center text-slate-500">{tr('Loading...')}</td></tr>}
            {!loading && filtered.length === 0 && (
              <tr><td colSpan="7" className="px-4 py-6 text-center text-slate-500">{tr('No medicines found')}</td></tr>
            )}
            {filtered.map((m) => (
              <tr key={m.id} className="hover:bg-slate-50">
                <td className="px-4 py-3 font-medium text-slate-800">{tr(m.label)}</td>
                <td className="px-4 py-3">{m.dispensingUnit}</td>
                <td className="px-4 py-3">
                  <span className={m.lowStock ? 'font-semibold text-red-600' : ''}>{m.available}</span>
                  {m.lowStock && <span className="ml-2 rounded-full bg-red-100 px-2 py-0.5 text-xs text-red-700">{tr('Low')}</span>}
                </td>
                <td className="px-4 py-3">{m.reorderLevel}</td>
                <td className="px-4 py-3">{Number(m.unitPrice).toFixed(2)}</td>
                <td className="px-4 py-3">
                  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                    m.active ? 'bg-green-100 text-green-700' : 'bg-red-100 text-red-700'}`}>
                    {m.active ? tr('Active') : tr('Inactive')}
                  </span>
                </td>
                <td className="px-4 py-3">
                  <div className="flex justify-end gap-1">
                    <button onClick={() => openEdit(m)} title={tr('Edit')} className="rounded p-2 text-slate-600 hover:bg-slate-100">
                      <Pencil size={16} />
                    </button>
                    <button onClick={() => toggleActive(m)} title={m.active ? tr('Deactivate') : tr('Activate')}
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

      {commonOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4">
          <div className="flex max-h-[85vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl bg-white shadow-xl">
            <div className="flex items-center justify-between border-b px-5 py-4">
              <div><h2 className="text-lg font-semibold text-slate-800">{tr('Common medicine catalogue')}</h2><p className="text-xs text-slate-500">{tr('Select medicines to copy into your institution catalogue. Prices and stock are configured separately.')}</p></div>
              <button onClick={() => setCommonOpen(false)} className="rounded-lg p-2 text-slate-500 hover:bg-slate-100"><X size={18} /></button>
            </div>
            <div className="border-b p-4"><input value={commonSearch} onChange={(e) => setCommonSearch(e.target.value)} placeholder={tr('Search common medicines...')} className={inputClass} /><p className="mt-2 text-xs text-slate-500">{selectedCommon.length} {tr('selected')}</p></div>
            <div className="min-h-0 flex-1 overflow-y-auto divide-y divide-slate-100">
              {commonItems.filter((m) => m.label.toLowerCase().includes(commonSearch.trim().toLowerCase())).map((m) => (
                <label key={m.id} className="flex cursor-pointer items-center gap-3 px-5 py-3 hover:bg-slate-50">
                  <input type="checkbox" checked={selectedCommon.includes(m.id)} onChange={(e) => setSelectedCommon((old) => e.target.checked ? [...old, m.id] : old.filter((id) => id !== m.id))} />
                  <span className="min-w-0 flex-1"><span className="block text-sm font-medium text-slate-800">{m.label}</span><span className="text-xs text-slate-500">{m.dispensingUnit}</span></span>
                </label>
              ))}
              {commonItems.length === 0 && <p className="p-6 text-center text-sm text-slate-500">{tr('No common medicines available yet')}</p>}
            </div>
            <div className="flex justify-end gap-2 border-t p-4"><button onClick={() => setCommonOpen(false)} className={btnGhost}>{tr('Cancel')}</button><button onClick={importCommon} disabled={!selectedCommon.length || importing} className={btnPrimary}>{importing ? tr('Importing...') : tr('Import selected')}</button></div>
          </div>
        </div>
      )}
      <Modal open={modal.open} onClose={close} title={modal.editing ? tr('Edit medicine') : tr('New medicine')}>
        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label className={labelClass}>{tr('Name (generic) *')}</label>
              <input name="name" value={form.name} onChange={handleChange} maxLength={120}
                className={inputClass} placeholder={tr('e.g. Amoxicillin')} required />
            </div>
            <div>
              <label className={labelClass}>{tr('Strength')}</label>
              <input name="strength" value={form.strength} onChange={handleChange} maxLength={40}
                className={inputClass} placeholder={tr('e.g. 500 mg')} />
            </div>
            <div>
              <label className={labelClass}>{tr('Form *')}</label>
              <select name="form" value={form.form} onChange={handleForm} className={inputClass}>
                {FORMS.map((f) => <option key={f.value} value={f.value}>{tr(f.label)}</option>)}
              </select>
            </div>
            <div>
              <label className={labelClass}>{tr('Dispensing unit *')}</label>
              <input name="dispensingUnit" value={form.dispensingUnit} onChange={handleChange}
                maxLength={20} className={inputClass} required />
            </div>
            <div>
              <label className={labelClass}>{tr('Reorder level *')}</label>
              <input name="reorderLevel" type="number" min="0" value={form.reorderLevel}
                onChange={handleChange} className={inputClass} required />
            </div>
            <div>
              <label className={labelClass}>{tr('Price per unit *')}</label>
              <input name="unitPrice" type="number" step="0.01" min="0" value={form.unitPrice}
                onChange={handleChange} className={inputClass} required />
            </div>
          </div>
          <p className="text-xs text-slate-500">{tr('A low-stock alert appears when the usable quantity falls to the reorder level (0 disables the alert).')}</p>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={close} className={btnGhost}>{tr('Cancel')}</button>
            <button type="submit" disabled={saving} className={btnPrimary}>{saving ? tr('Saving...') : tr('Save')}</button>
          </div>
        </form>
      </Modal>
    </div>
  )
}
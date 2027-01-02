import { useEffect, useState } from 'react'
import { useI18n } from '../../i18n/useI18n'
import toast from 'react-hot-toast'
import { Plus, Search } from 'lucide-react'
import api from '../../api/axiosClient'
import { getErrorMessage } from '../../utils/errors'
import { FORMS, unitForForm } from '../../utils/pharmacy'
import { inputClass, labelClass, btnPrimary } from '../../utils/styles'

const EMPTY = { name: '', strength: '', form: 'TABLET', dispensingUnit: 'tablet' }

export default function CommonMedicines() {
  const { tr } = useI18n()
  const [items, setItems] = useState([])
  const [form, setForm] = useState(EMPTY)
  const [search, setSearch] = useState('')
  const [saving, setSaving] = useState(false)

  const load = async () => {
    try { const { data } = await api.get('/common-medications'); setItems(data) }
    catch (err) { toast.error(getErrorMessage(err, tr('Failed to load common medicines'))) }
  }
  useEffect(() => { load() }, [])

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      await api.post('/common-medications', { ...form, strength: form.strength.trim() || null })
      toast.success(tr('Common medicine added'))
      setForm(EMPTY)
      load()
    } catch (err) { toast.error(getErrorMessage(err)) }
    finally { setSaving(false) }
  }

  const filtered = items.filter((m) => m.label.toLowerCase().includes(search.trim().toLowerCase()))

  return (
    <div className="space-y-5">
      <div><h1 className="text-2xl font-semibold text-slate-800">{tr('Common medicine catalogue')}</h1><p className="mt-1 text-sm text-slate-500">{tr('Manage the shared medicine list available for import by every institution.')}</p></div>
      <form onSubmit={submit} className="rounded-2xl bg-white p-5 shadow-sm">
        <h2 className="mb-4 text-base font-semibold text-slate-800">{tr('Add a common medicine')}</h2>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div><label className={labelClass}>{tr('Generic name')} *</label><input className={inputClass} maxLength={120} required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="e.g. Amoxicillin" /></div>
          <div><label className={labelClass}>{tr('Strength')}</label><input className={inputClass} maxLength={40} value={form.strength} onChange={(e) => setForm({ ...form, strength: e.target.value })} placeholder="e.g. 500 mg" /></div>
          <div><label className={labelClass}>{tr('Dosage form')} *</label><select className={inputClass} value={form.form} onChange={(e) => setForm({ ...form, form: e.target.value, dispensingUnit: unitForForm(e.target.value) })}>{FORMS.map((f) => <option key={f.value} value={f.value}>{tr(f.label)}</option>)}</select></div>
          <div><label className={labelClass}>{tr('Dispensing unit')} *</label><input className={inputClass} required maxLength={20} value={form.dispensingUnit} onChange={(e) => setForm({ ...form, dispensingUnit: e.target.value })} /></div>
        </div>
        <div className="mt-4 flex justify-end"><button className={btnPrimary} disabled={saving}><Plus size={16} /> {saving ? tr('Saving...') : tr('Add to shared catalogue')}</button></div>
      </form>
      <div className="flex items-center justify-between gap-3"><h2 className="font-semibold text-slate-800">{tr('Shared medicines')} ({items.length})</h2><div className="relative w-full max-w-xs"><Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" /><input className={inputClass + ' pl-9'} value={search} onChange={(e) => setSearch(e.target.value)} placeholder={tr('Search medicines...')} /></div></div>
      <div className="overflow-x-auto rounded-2xl bg-white shadow-sm"><table className="min-w-full text-sm"><thead className="bg-slate-50 text-left text-slate-600"><tr><th className="px-4 py-3">{tr('Medicine')}</th><th className="px-4 py-3">{tr('Form')}</th><th className="px-4 py-3">{tr('Dispensing unit')}</th></tr></thead><tbody className="divide-y divide-slate-100">{filtered.map((m) => <tr key={m.id}><td className="px-4 py-3 font-medium text-slate-800">{m.label}</td><td className="px-4 py-3">{m.form}</td><td className="px-4 py-3">{m.dispensingUnit}</td></tr>)}{filtered.length === 0 && <tr><td colSpan="3" className="px-4 py-6 text-center text-slate-500">{tr('No medicines found')}</td></tr>}</tbody></table></div>
    </div>
  )
}

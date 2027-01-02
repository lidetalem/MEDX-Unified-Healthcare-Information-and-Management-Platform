import { useI18n } from '../i18n/useI18n'
import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import toast from 'react-hot-toast'
import { Download, Paperclip, Trash2, Upload } from 'lucide-react'
import api from '../api/axiosClient'
import { getErrorMessage } from '../utils/errors'
import { fileSize } from '../utils/format'
import { btnGhost } from '../utils/styles'

const saveAs = (url, name) => {
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
}

/** Lists the files of a lab order. Uploading is shown only when canUpload is true. */
export default function Attachments({ ownerType, ownerId, canUpload = false, canDelete = false, onChange }) {
  const { tr } = useI18n()
  const [files, setFiles] = useState([])
  const [uploading, setUploading] = useState(false)
  const [preview, setPreview] = useState(null)
  const input = useRef(null)

  const load = () =>
    api.get('/attachments', { params: { ownerType, ownerId } })
      .then(({ data }) => { setFiles(data); onChange?.(data) })
      .catch(() => setFiles([]))

  useEffect(() => { load() }, [ownerType, ownerId])

  const upload = async (e) => {
    const file = e.target.files?.[0]
    if (!file) return
    const form = new FormData()
    form.append('file', file)
    setUploading(true)
    try {
      await api.post('/attachments', form, { params: { ownerType, ownerId } })
      toast.success(tr('File uploaded'))
      load()
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Upload failed')))
    } finally {
      setUploading(false)
      if (input.current) input.current.value = ''
    }
  }

  // Free the temporary link when the preview closes
  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview.url) }, [preview])

  // The request needs the login token, so the file is fetched and shown from a temporary local link.
  // Images and PDFs open in a preview; other files are downloaded.
  const open = async (f) => {
    try {
      const res = await api.get(`/attachments/${f.id}/download`, { responseType: 'blob' })
      const url = URL.createObjectURL(res.data)
      const type = res.data.type
      if (/^image\/(png|jpeg|gif|webp)/.test(type) || type.startsWith('application/pdf')) {
        setPreview({ url, name: f.fileName, isPdf: type.startsWith('application/pdf') })
      } else {
        saveAs(url, f.fileName)
        setTimeout(() => URL.revokeObjectURL(url), 60000)
      }
    } catch (err) {
      toast.error(getErrorMessage(err, tr('Could not open the file')))
    }
  }

  const remove = async (f) => {
    if (!window.confirm(tr('Remove {fileName}?', { fileName: f.fileName }))) return
    try {
      await api.delete(`/attachments/${f.id}`)
      load()
    } catch (err) {
      toast.error(getErrorMessage(err))
    }
  }

  return (
    <div className="space-y-2">
      {files.length === 0 && <p className="text-sm text-slate-500">{tr('No files attached.')}</p>}
      <ul className="divide-y divide-slate-100 text-sm">
        {files.map((f) => (
          <li key={f.id} className="flex items-center justify-between gap-2 py-2">
            <span className="flex min-w-0 items-center gap-2 text-slate-800">
              <Paperclip size={14} className="shrink-0 text-slate-400" />
              <span className="truncate">{f.fileName}</span>
              <span className="shrink-0 text-xs text-slate-500">{fileSize(f.sizeBytes)}</span>
            </span>
            <span className="flex shrink-0 gap-1">
              <button type="button" title={tr('Open')} onClick={() => open(f)} className="rounded p-1.5 text-slate-600 hover:bg-slate-100">
                <Download size={15} />
              </button>
              {canDelete && (
                <button type="button" title={tr('Remove')} onClick={() => remove(f)} className="rounded p-1.5 text-red-600 hover:bg-red-50">
                  <Trash2 size={15} />
                </button>
              )}
            </span>
          </li>
        ))}
      </ul>
      {canUpload && (
        <div>
          <input ref={input} type="file" onChange={upload} className="hidden"
            accept=".pdf,.png,.jpg,.jpeg,.gif,.webp,.txt" />
          <button type="button" disabled={uploading} onClick={() => input.current?.click()} className={btnGhost}>
            <Upload size={16} /> {uploading ? tr('Uploading...') : tr('Upload file')}
          </button>
        </div>
      )}
      {preview && createPortal(
        <div className="fixed inset-0 z-[60] flex flex-col bg-black/80 p-4" role="dialog" aria-label={preview.name}>
          <div className="mb-3 flex items-center justify-between gap-3 text-sm text-white">
            <span className="truncate">{preview.name}</span>
            <span className="flex shrink-0 gap-2">
              <button type="button" onClick={() => saveAs(preview.url, preview.name)} className="rounded border border-white/40 px-3 py-1">{tr('Download')}</button>
              <button type="button" onClick={() => setPreview(null)} className="rounded border border-white/40 px-3 py-1">{tr('Close')}</button>
            </span>
          </div>
          {preview.isPdf
            ? <iframe src={preview.url} title={preview.name} className="min-h-0 flex-1 bg-white" />
            : <img src={preview.url} alt={preview.name} className="min-h-0 flex-1 object-contain" />}
        </div>,
        document.body,
      )}
    </div>
  )
}

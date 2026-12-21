import { useEffect, useState } from 'react'
import api from '../../api/axiosClient'
import RecordsView from '../../components/RecordsView'

export default function PortalRecords() {
  const [records, setRecords] = useState(null)

  useEffect(() => { api.get('/me/records').then((r) => setRecords(r.data)).catch(() => setRecords(false)) }, [])

  return (
    <div className="mx-auto max-w-3xl space-y-4">
      <h1 className="text-2xl font-semibold text-slate-800">My medical records</h1>
      <div className="rounded-2xl bg-white p-6 shadow-sm">
        {records === null && <p className="text-sm text-slate-500">Loading...</p>}
        {records === false && <p className="text-sm text-red-600">Your records could not be loaded.</p>}
        {records && <RecordsView records={records} />}
      </div>
    </div>
  )
}

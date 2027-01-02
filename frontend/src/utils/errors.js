import { tr } from '../i18n'

/** Returns the most useful message from an API error. */
export function getErrorMessage(err, fallback = 'Something went wrong') {
  const data = err?.response?.data
  if (data?.details) {
    const first = Object.values(data.details)[0]
    if (first) return tr(first)
  }
  return tr(data?.message || fallback)
}
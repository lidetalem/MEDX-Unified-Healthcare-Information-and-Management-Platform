export const QUEUE_STATUS = {
  WAITING: { label: 'Waiting', cls: 'bg-amber-100 text-amber-700' },
  CALLED: { label: 'Called', cls: 'bg-blue-100 text-blue-700' },
  IN_CONSULTATION: { label: 'In consultation', cls: 'bg-indigo-100 text-indigo-700' },
  DONE: { label: 'Done', cls: 'bg-green-100 text-green-700' },
  CANCELLED: { label: 'Cancelled', cls: 'bg-slate-200 text-slate-700' },
  NO_SHOW: { label: 'No show', cls: 'bg-red-100 text-red-700' },
}

export const REFERRAL_STATUS = {
  PENDING: { label: 'Pending', cls: 'bg-amber-100 text-amber-700' },
  ACCEPTED: { label: 'Accepted', cls: 'bg-blue-100 text-blue-700' },
  REJECTED: { label: 'Rejected', cls: 'bg-red-100 text-red-700' },
  COMPLETED: { label: 'Completed', cls: 'bg-green-100 text-green-700' },
  CANCELLED: { label: 'Cancelled', cls: 'bg-slate-200 text-slate-700' },
}

export const INVOICE_STATUS = {
  UNPAID: { label: 'Pending', cls: 'bg-amber-100 text-amber-700' },
  PARTIALLY_PAID: { label: 'Partly paid', cls: 'bg-blue-100 text-blue-700' },
  PAID: { label: 'Paid', cls: 'bg-green-100 text-green-700' },
  VOID: { label: 'Void', cls: 'bg-slate-200 text-slate-700' },
}

export const ACCESS_STATUS = {
  PENDING: { label: 'Waiting for patient', cls: 'bg-amber-100 text-amber-700' },
  APPROVED: { label: 'Approved', cls: 'bg-green-100 text-green-700' },
  REJECTED: { label: 'Rejected', cls: 'bg-red-100 text-red-700' },
  REVOKED: { label: 'Revoked', cls: 'bg-slate-200 text-slate-700' },
  EXPIRED: { label: 'Expired', cls: 'bg-slate-200 text-slate-700' },
}

export const ACCESS_SCOPES = [
  { value: 'DIAGNOSES', label: 'Diagnoses and consultations' },
  { value: 'LAB_RESULTS', label: 'Laboratory results' },
  { value: 'PRESCRIPTIONS', label: 'Prescriptions' },
]
export const scopeLabel = (v) => ACCESS_SCOPES.find((s) => s.value === v)?.label || v

export const PAYMENT_METHODS = {
  CASH: 'Cash', MOBILE_MONEY: 'Mobile money', CARD: 'Card', BANK_TRANSFER: 'Bank transfer',
}

export const PRIORITY_BADGE = {
  URGENT: 'bg-red-100 text-red-700',
  EMERGENCY: 'bg-red-100 text-red-700',
}

export const CHARGE_STATUS = {
  PENDING: { label: 'Pending', cls: 'bg-amber-100 text-amber-700' },
  PARTIALLY_PAID: { label: 'Partially paid', cls: 'bg-blue-100 text-blue-700' },
  PAID: { label: 'Paid', cls: 'bg-green-100 text-green-700' },
  APPROVED: { label: 'Approved', cls: 'bg-indigo-100 text-indigo-700' },
}

export const APPROVAL_TYPES = {
  EMERGENCY: 'Emergency', INSURANCE: 'Insurance', CREDIT: 'Credit arrangement', PARTIAL_PAYMENT: 'Partial payment',
}

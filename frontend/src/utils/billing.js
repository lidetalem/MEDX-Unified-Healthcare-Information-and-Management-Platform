export const CURRENCY = 'ETB'

export const money = (v) =>
  Number(v ?? 0).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

export const INVOICE_STATUS = {
  UNPAID: { label: 'Unpaid', cls: 'bg-red-100 text-red-700' },
  PARTIALLY_PAID: { label: 'Partially paid', cls: 'bg-amber-100 text-amber-700' },
  PAID: { label: 'Paid', cls: 'bg-green-100 text-green-700' },
  VOID: { label: 'Void', cls: 'bg-slate-200 text-slate-700' },
}

export const PAYMENT_METHODS = {
  CASH: 'Cash',
  MOBILE_MONEY: 'Mobile money',
  BANK_TRANSFER: 'Bank transfer',
}

export const ITEM_TYPE = {
  SERVICE: { label: 'Service', cls: 'bg-blue-100 text-blue-700' },
  LAB: { label: 'Laboratory', cls: 'bg-purple-100 text-purple-700' },
  MEDICATION: { label: 'Medicine', cls: 'bg-teal-100 text-teal-700' },
}
#!/usr/bin/env python3
"""End-to-end check of the payment gate against a running stack with the demo data."""
import json
import sys
import urllib.error
import urllib.request

API = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080/api/v1"


def call(token, method, path, body=None, expect=200):
    req = urllib.request.Request(API + path, method=method,
                                 data=None if body is None else json.dumps(body).encode())
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=30) as res:
            code, text = res.status, res.read()
    except urllib.error.HTTPError as err:
        code, text = err.code, err.read()
    allowed = expect if isinstance(expect, tuple) else (expect,)
    if code not in allowed:
        sys.exit(f"::error::{method} {path} returned {code}, expected {allowed}: {text[:300]}")
    return json.loads(text) if text else None


def login(user):
    return call(None, "POST", "/auth/login", {"username": user, "password": "Demo@12345"})["token"]


doctor, cashier, admin = login("hosp.doctor"), login("hosp.cashier"), login("hosp.admin")
lab, pharmacy, reception = login("hosp.lab"), login("hosp.pharmacist"), login("hosp.reception")
other_admin = login("clinic.admin")

# a fresh patient, so the run does not depend on the demo visits
patient = call(reception, "POST", "/patients", {
    "firstName": "Payment", "lastName": "Flowtest", "gender": "FEMALE",
    "dateOfBirth": "1990-01-01", "phone": "+251911999999"}, expect=(200, 201))

# check-in: the fee is billed once, before any consultation exists
doctors = call(reception, "GET", "/queue/doctors")
me = next(d for d in doctors if d["departmentId"] is not None)
walkin = call(reception, "POST", "/patients", {
    "firstName": "Checkin", "lastName": "Flowtest", "gender": "MALE",
    "dateOfBirth": "1991-01-01", "phone": "+251911888888"}, expect=(200, 201))
ticket = call(reception, "POST", "/queue", {
    "patientId": walkin["id"], "departmentId": me["departmentId"], "doctorId": me["id"]}, expect=(200, 201))


def bills(pid):
    return call(cashier, "GET", f"/billing/invoices?patientId={pid}")["content"]


before = bills(walkin["id"])
assert len(before) == 1 and before[0]["status"] == "UNPAID" and before[0]["encounterId"] is None, before
call(reception, "POST", f"/queue/{ticket['id']}/cancel")
assert bills(walkin["id"])[0]["status"] == "VOID"

visit = call(doctor, "POST", "/encounters", {"patientId": patient["id"]}, expect=(200, 201))
vid = visit["id"]


def charges():
    return call(cashier, "GET", f"/clearance/encounters/{vid}")


fee = charges()[0]
assert fee["sourceType"] == "CONSULTATION" and fee["status"] == "PENDING", fee
notes = {"chiefComplaint": "Fever", "diagnosis": "Check", "notes": ""}
call(doctor, "PUT", f"/encounters/{vid}", notes, expect=402)
invoice = fee["invoiceId"]
call(doctor, "POST", f"/billing/invoices/{invoice}/payments", {"amount": 1, "method": "CASH"}, expect=403)
call(cashier, "POST", f"/billing/invoices/{invoice}/payments", {"amount": fee["amount"], "method": "CASH"})
assert charges()[0]["status"] == "PAID"
call(doctor, "PUT", f"/encounters/{vid}", notes)

# laboratory: blocked until approved or paid
test = next(t for t in call(doctor, "GET", "/lab/tests") if t["price"] > 0)
order = call(doctor, "POST", "/lab/orders", {"encounterId": vid, "testIds": [test["id"]]}, expect=(200, 201))[0]
call(lab, "POST", f"/lab/orders/{order['id']}/collect", expect=402)


def lab_sees():
    rows = call(lab, "GET", f"/lab/orders?encounterId={vid}")["content"]
    return any(r["id"] == order["id"] for r in rows)


assert not lab_sees(), "an unpaid request reached the laboratory"
item = next(c for c in charges() if c["sourceType"] == "LAB_ORDER")
approve = f"/clearance/charges/{item['itemId']}/authorize"
call(lab, "POST", approve, {"type": "EMERGENCY", "reason": "Urgent case"}, expect=403)
call(cashier, "POST", approve, {"type": "INSURANCE", "reason": "Insured patient"}, expect=400)
call(cashier, "POST", approve, {"type": "CREDIT", "reason": "Will pay later", "reference": "X-1"}, expect=403)
call(doctor, "POST", approve, {"type": "EMERGENCY", "reason": ""}, expect=400)
call(other_admin, "POST", approve, {"type": "EMERGENCY", "reason": "Other hospital"}, expect=404)
assert call(other_admin, "GET", f"/clearance/encounters/{vid}") == []
assert call(doctor, "POST", approve, {"type": "EMERGENCY", "reason": "Severe illness"})["status"] == "APPROVED"
assert lab_sees(), "an approved request did not reach the laboratory"
call(lab, "POST", f"/lab/orders/{order['id']}/collect")
call(doctor, "POST", f"/clearance/charges/{item['itemId']}/revoke", {"reason": "Changed mind"}, expect=409)

# pharmacy: partial payment releases only the paid units
medicine = next(m for m in call(doctor, "GET", "/pharmacy/medications")
                if m["unitPrice"] > 0 and m["available"] >= 2)
rx = call(doctor, "POST", "/prescriptions", {"encounterId": vid, "items": [{
    "medicationId": medicine["id"], "dosage": "1", "frequency": "daily", "duration": "2 days",
    "quantity": 2}]}, expect=(200, 201))
line = rx["items"][0]["id"]


def dispense(qty, expect):
    call(pharmacy, "POST", f"/prescriptions/{rx['id']}/dispense",
         {"items": [{"itemId": line, "quantity": qty}]}, expect=expect)


dispense(1, 402)
# paying for one unit releases one unit (the approved lab test does not take the cash)
call(cashier, "POST", f"/billing/invoices/{invoice}/payments", {"amount": medicine["unitPrice"], "method": "CASH"})
dispense(2, 402)
dispense(1, 200)

history = call(cashier, "GET", f"/clearance/invoices/{invoice}/history")
assert {"PAYMENT", "AUTHORIZED", "RELEASED"} <= {e["action"] for e in history}
assert all(e["staffName"] and e["reason"] and e["at"] for e in history)
assert any(b["patientId"] == patient["id"] for b in call(admin, "GET", "/clearance/balances"))
assert not any(b["patientId"] == patient["id"] for b in call(other_admin, "GET", "/clearance/balances"))
print("Payment flow test passed")

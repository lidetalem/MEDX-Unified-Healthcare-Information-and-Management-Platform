-- Bring the Cashier role back (reverses V11 without editing it).
ALTER TABLE app_user DROP CONSTRAINT IF EXISTS chk_app_user_role;
ALTER TABLE app_user ADD CONSTRAINT chk_app_user_role CHECK (role IN
    ('SUPER_ADMIN', 'INSTITUTION_ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST',
     'LAB_TECHNICIAN', 'PHARMACIST', 'CASHIER', 'PATIENT'));

-- Restore the demo cashier: switch it back on if V11 turned it off ...
UPDATE app_user SET role = 'CASHIER', is_active = TRUE
WHERE username = 'hosp.cashier'
  AND institution_id IN (SELECT id FROM institution WHERE license_no = 'DEMO-HOSP-001');

-- ... or create it if this database never had it (password: Demo@12345).
INSERT INTO app_user (institution_id, username, password, full_name, role)
SELECT id, 'hosp.cashier', '$2a$10$rKhr9oz/AL24DM9U8XLlROnqb9Hs51WJUfgKTap6.f2RiEW6R/mVK', 'Tigist Haile', 'CASHIER'
FROM institution
WHERE license_no = 'DEMO-HOSP-001'
  AND NOT EXISTS (SELECT 1 FROM app_user WHERE username = 'hosp.cashier');

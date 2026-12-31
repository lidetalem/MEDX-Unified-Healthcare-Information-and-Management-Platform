-- Billing is handled by the hospital admin. Old cashier accounts are switched off,
-- and kept so that past invoices and payments still show who handled them.
UPDATE app_user SET role = 'RECEPTIONIST', is_active = FALSE WHERE role = 'CASHIER';

ALTER TABLE app_user ADD CONSTRAINT chk_app_user_role CHECK (role IN
    ('SUPER_ADMIN', 'INSTITUTION_ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST',
     'LAB_TECHNICIAN', 'PHARMACIST', 'PATIENT'));

-- Radiology is postponed to a later version of the platform.
-- WARNING: this permanently removes existing radiology orders and images.

DELETE FROM attachment_content WHERE storage_key IN
    (SELECT storage_key FROM attachment WHERE owner_type = 'RADIOLOGY_ORDER');
DELETE FROM attachment WHERE owner_type = 'RADIOLOGY_ORDER';
DROP TABLE radiology_order;
DROP TABLE radiology_exam;

-- Keep invoice totals and history intact
UPDATE invoice_item SET category = 'OTHER' WHERE category = 'RADIOLOGY';

-- Old radiology staff accounts are switched off (the role no longer exists)
UPDATE app_user SET role = 'LAB_TECHNICIAN', is_active = FALSE
    WHERE role IN ('RADIOLOGY_TECHNICIAN', 'RADIOLOGIST');
DELETE FROM notification WHERE type = 'RADIOLOGY';

-- Remove the imaging scope from sharing grants and referrals
UPDATE access_request SET status = 'REVOKED', scopes = 'DIAGNOSES' WHERE scopes = 'IMAGING';
UPDATE access_request SET scopes = trim(BOTH ',' FROM replace(replace(',' || scopes || ',', ',IMAGING,', ','), ',,', ','))
    WHERE scopes LIKE '%IMAGING%';
UPDATE referral SET attachments = NULLIF(trim(BOTH ',' FROM replace(',' || attachments || ',', ',IMAGING,', ',')), '')
    WHERE attachments LIKE '%IMAGING%';

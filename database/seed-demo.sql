-- MedNexus demo data. ALL people and institutions are invented.
-- Run AFTER the backend has started once (it creates the tables).
-- Neon: SQL Editor > paste this whole file > Run.   psql: psql "$DATABASE_URL" -f database/seed-demo.sql
-- Running it a second time does nothing. Every demo account uses the password Demo@12345.
-- Demo use only: this password is public in the repository.
DO $seed$
DECLARE
    pw    CONSTANT text := '$2a$10$rKhr9oz/AL24DM9U8XLlROnqb9Hs51WJUfgKTap6.f2RiEW6R/mVK';
    nowt  timestamp := timezone('Africa/Addis_Ababa', now());
    today date;
    h bigint; c bigint; hc bigint; ph bigint; pend bigint;
    d_opd bigint; d_ped bigint; d_clin bigint; d_hc bigint;
    u_admin bigint; u_doc bigint; u_doc2 bigint; u_nurse bigint; u_lab bigint; u_pharm bigint; u_cash bigint; u_rec bigint;
    u_cadmin bigint; u_cdoc bigint; u_hdoc bigint;
    pid bigint[] := '{}';  -- hospital patients
    gid bigint; p bigint; i int; r record;
    a bigint; e bigint; t_cbc bigint; t_glu bigint; t_mal bigint; o bigint;
    m_amox bigint; m_para bigint; m_met bigint; b_amox bigint; b_para bigint; b_met bigint;
    rx bigint; inv bigint; shared_gid bigint; shared_clinic bigint;
BEGIN
    today := nowt::date;
    IF EXISTS (SELECT 1 FROM institution WHERE license_no = 'DEMO-HOSP-001') THEN
        RAISE NOTICE 'Demo data already exists, nothing to do.';
        RETURN;
    END IF;

    -- institutions
    INSERT INTO institution (name,type,region,city,phone,license_no,status,is_active,contact_email,consultation_fee)
    VALUES ('Blue Nile Demo Hospital','HOSPITAL','Amhara','Bahir Dar','+251582000001','DEMO-HOSP-001','APPROVED',true,'info@bluenile.demo',150) RETURNING id INTO h;
    INSERT INTO institution (name,type,region,city,phone,license_no,status,is_active,contact_email,consultation_fee)
    VALUES ('Sheger Demo Clinic','CLINIC','Addis Ababa','Addis Ababa','+251112000002','DEMO-CLIN-001','APPROVED',true,'info@sheger.demo',200) RETURNING id INTO c;
    INSERT INTO institution (name,type,region,city,phone,license_no,status,is_active,contact_email,consultation_fee)
    VALUES ('Fasil Demo Health Center','HEALTH_CENTER','Amhara','Gondar','+251581000003','DEMO-HC-001','APPROVED',true,'info@fasil.demo',50) RETURNING id INTO hc;
    INSERT INTO institution (name,type,region,city,phone,license_no,status,is_active,contact_email)
    VALUES ('Tana Demo Pharmacy','PHARMACY','Amhara','Bahir Dar','+251582000004','DEMO-PHAR-001','APPROVED',true,'info@tanapharm.demo') RETURNING id INTO ph;
    INSERT INTO institution (name,type,region,city,phone,license_no,status,is_active,contact_email)
    VALUES ('Hawassa Demo Clinic (awaiting approval)','CLINIC','Sidama','Hawassa','+251462000005','DEMO-PEND-001','PENDING',false,'info@hawassa.demo') RETURNING id INTO pend;

    -- departments
    INSERT INTO department (institution_id,name) VALUES (h,'Outpatient') RETURNING id INTO d_opd;
    INSERT INTO department (institution_id,name) VALUES (h,'Pediatrics') RETURNING id INTO d_ped;
    INSERT INTO department (institution_id,name) VALUES (h,'Laboratory'), (h,'Pharmacy');
    INSERT INTO department (institution_id,name) VALUES (c,'General Practice') RETURNING id INTO d_clin;
    INSERT INTO department (institution_id,name) VALUES (hc,'Outpatient') RETURNING id INTO d_hc;

    -- staff
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (h,'hosp.admin',pw,'Almaz Tesfaye','INSTITUTION_ADMIN') RETURNING id INTO u_admin;
    INSERT INTO app_user (institution_id,username,password,full_name,role,department_id) VALUES (h,'hosp.doctor',pw,'Dr. Dawit Bekele','DOCTOR',d_opd) RETURNING id INTO u_doc;
    INSERT INTO app_user (institution_id,username,password,full_name,role,department_id) VALUES (h,'hosp.doctor2',pw,'Dr. Hana Girma','DOCTOR',d_ped) RETURNING id INTO u_doc2;
    INSERT INTO app_user (institution_id,username,password,full_name,role,department_id) VALUES (h,'hosp.nurse',pw,'Sara Mulugeta','NURSE',d_opd) RETURNING id INTO u_nurse;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (h,'hosp.reception',pw,'Meron Alemu','RECEPTIONIST') RETURNING id INTO u_rec;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (h,'hosp.lab',pw,'Yonas Kebede','LAB_TECHNICIAN') RETURNING id INTO u_lab;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (h,'hosp.pharmacist',pw,'Bethlehem Assefa','PHARMACIST') RETURNING id INTO u_pharm;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (h,'hosp.cashier',pw,'Tigist Haile','CASHIER') RETURNING id INTO u_cash;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (c,'clinic.admin',pw,'Samuel Tadesse','INSTITUTION_ADMIN') RETURNING id INTO u_cadmin;
    INSERT INTO app_user (institution_id,username,password,full_name,role,department_id) VALUES (c,'clinic.doctor',pw,'Dr. Selam Worku','DOCTOR',d_clin) RETURNING id INTO u_cdoc;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (c,'clinic.reception',pw,'Liya Negash','RECEPTIONIST');
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (hc,'hc.admin',pw,'Getachew Molla','INSTITUTION_ADMIN');
    INSERT INTO app_user (institution_id,username,password,full_name,role,department_id) VALUES (hc,'hc.doctor',pw,'Dr. Abel Fikru','DOCTOR',d_hc) RETURNING id INTO u_hdoc;
    INSERT INTO app_user (institution_id,username,password,full_name,role) VALUES (ph,'pharmacy.admin',pw,'Rahel Desta','INSTITUTION_ADMIN');
    INSERT INTO app_user (institution_id,username,password,full_name,role,is_active) VALUES (pend,'pending.admin',pw,'Kidus Lemma','INSTITUTION_ADMIN',false);

    -- patients: global identity + local record with an MRN
    FOR r IN SELECT * FROM (VALUES
        (h,'Abebe','Kassa','MALE','1985-03-12','0911000001','O+'),
        (h,'Tirunesh','Ayele','FEMALE','1992-07-25','0911000002','A+'),
        (h,'Mulu','Gebre','FEMALE','1960-01-08','0911000003','B+'),
        (h,'Henok','Tsegaye','MALE','2018-11-02','0911000004','O-'),
        (h,'Frehiwot','Demissie','FEMALE','2001-05-19','0911000005','AB+'),
        (h,'Biniam','Zewdu','MALE','1978-09-30','0911000006','A-'),
        (h,'Kalkidan','Shiferaw','FEMALE','1996-12-14','0911000007','O+'),
        (h,'Tesfahun','Alene','MALE','1949-04-03','0911000008','B-'),
        (c,'Eden','Solomon','FEMALE','1990-02-17','0922000001','A+'),
        (c,'Nahom','Berhanu','MALE','2010-08-09','0922000002','O+'),
        (hc,'Zewditu','Mengistu','FEMALE','1971-06-21','0933000001','B+'),
        (hc,'Fitsum','Adane','MALE','2004-10-27','0933000002','AB-')
    ) AS v(inst,fn,ln,g,dob,phone,bt) LOOP
        INSERT INTO global_patient (global_id,first_name,last_name,gender,date_of_birth,phone)
        VALUES ('MNX-' || lpad(nextval('global_patient_seq')::text,10,'0'),r.fn,r.ln,r.g,r.dob::date,r.phone) RETURNING id INTO gid;
        INSERT INTO mrn_counter VALUES (r.inst,1) ON CONFLICT (institution_id) DO UPDATE SET last_number = mrn_counter.last_number+1 RETURNING last_number INTO i;
        INSERT INTO patient (institution_id,mrn,first_name,last_name,gender,date_of_birth,phone,address,blood_type,global_patient_id)
        VALUES (r.inst,'MRN-'||lpad(i::text,6,'0'),r.fn,r.ln,r.g,r.dob::date,r.phone,'Demo address',r.bt,gid) RETURNING id INTO p;
        IF r.inst = h THEN pid := pid || p; END IF;
        IF r.fn = 'Abebe' THEN shared_gid := gid; END IF;
    END LOOP;

    -- Abebe is also registered at the clinic (same global ID)
    INSERT INTO mrn_counter VALUES (c,1) ON CONFLICT (institution_id) DO UPDATE SET last_number = mrn_counter.last_number+1 RETURNING last_number INTO i;
    INSERT INTO patient (institution_id,mrn,first_name,last_name,gender,date_of_birth,phone,blood_type,global_patient_id)
    VALUES (c,'MRN-'||lpad(i::text,6,'0'),'Abebe','Kassa','MALE','1985-03-12','0911000001','O+',shared_gid) RETURNING id INTO shared_clinic;

    -- patient portal account
    INSERT INTO app_user (username,password,full_name,role,global_patient_id) VALUES ('patient.abebe',pw,'Abebe Kassa','PATIENT',shared_gid);

    -- catalogs
    INSERT INTO lab_test (institution_id,name,code,result_type,unit,ref_low,ref_high,price) VALUES (h,'Hemoglobin','HGB','NUMERIC','g/dL',12,17.5,120) RETURNING id INTO t_cbc;
    INSERT INTO lab_test (institution_id,name,code,result_type,unit,ref_low,ref_high,price) VALUES (h,'Fasting blood glucose','FBG','NUMERIC','mg/dL',70,100,90) RETURNING id INTO t_glu;
    INSERT INTO lab_test (institution_id,name,code,result_type,reference_text,price) VALUES (h,'Malaria blood film','MAL','TEXT','Negative',80) RETURNING id INTO t_mal;

    INSERT INTO medication (institution_id,name,strength,form,dispensing_unit,reorder_level,unit_price) VALUES (h,'Amoxicillin','500 mg','CAPSULE','capsule',100,4) RETURNING id INTO m_amox;
    INSERT INTO medication (institution_id,name,strength,form,dispensing_unit,reorder_level,unit_price) VALUES (h,'Paracetamol','500 mg','TABLET','tablet',200,1.5) RETURNING id INTO m_para;
    INSERT INTO medication (institution_id,name,strength,form,dispensing_unit,reorder_level,unit_price) VALUES (h,'Metformin','500 mg','TABLET','tablet',150,3) RETURNING id INTO m_met;
    INSERT INTO stock_batch (institution_id,medication_id,batch_no,expiry_date,quantity_received,quantity_remaining,unit_cost,supplier,received_at,received_by)
    VALUES (h,m_amox,'AMX-01',today+400,500,479,2.5,'Demo Supplier',nowt-interval '20 days',u_pharm) RETURNING id INTO b_amox;
    INSERT INTO stock_batch (institution_id,medication_id,batch_no,expiry_date,quantity_received,quantity_remaining,unit_cost,supplier,received_at,received_by)
    VALUES (h,m_para,'PCM-01',today+600,1000,1000,0.8,'Demo Supplier',nowt-interval '20 days',u_pharm) RETURNING id INTO b_para;
    -- low stock and close to expiry, so the warnings have something to show
    INSERT INTO stock_batch (institution_id,medication_id,batch_no,expiry_date,quantity_received,quantity_remaining,unit_cost,supplier,received_at,received_by)
    VALUES (h,m_met,'MET-01',today+45,90,90,1.8,'Demo Supplier',nowt-interval '60 days',u_pharm) RETURNING id INTO b_met;
    INSERT INTO stock_movement (institution_id,medication_id,batch_id,type,quantity,created_by)
    SELECT institution_id,medication_id,id,'RECEIVE',quantity_received,u_pharm FROM stock_batch WHERE institution_id=h;

    -- finished consultation 1 (billed and paid): lab result + dispensed prescription
    INSERT INTO encounter (institution_id,patient_id,doctor_id,status,visit_date,chief_complaint,diagnosis,notes,completed_at,created_by,billing_status)
    VALUES (h,pid[1],u_doc,'COMPLETED',nowt-interval '3 days','Fever and cough for four days','Acute respiratory infection','Rest and fluids. Return if breathing worsens.',nowt-interval '3 days'+interval '40 min',u_doc,'PAID') RETURNING id INTO e;
    INSERT INTO vital_sign (institution_id,encounter_id,temperature,pulse,bp_systolic,bp_diastolic,respiratory_rate,oxygen_saturation,weight_kg,height_cm,recorded_by)
    VALUES (h,e,38.4,96,122,80,20,96,70,172,u_nurse);
    INSERT INTO lab_order (institution_id,encounter_id,patient_id,test_id,test_name,price,priority,status,ordered_by,ordered_at,collected_at,collected_by)
    VALUES (h,e,pid[1],t_cbc,'Hemoglobin',120,'ROUTINE','COMPLETED',u_doc,nowt-interval '3 days',nowt-interval '3 days',u_lab) RETURNING id INTO o;
    INSERT INTO lab_result (institution_id,lab_order_id,result_value,unit,reference_range,flag,technician_id,resulted_at)
    VALUES (h,o,'14.1','g/dL','12 - 17.5','NORMAL',u_lab,nowt-interval '3 days');
    INSERT INTO prescription (institution_id,encounter_id,patient_id,doctor_id,status,prescribed_at,dispensed_by,dispensed_at)
    VALUES (h,e,pid[1],u_doc,'DISPENSED',nowt-interval '3 days',u_pharm,nowt-interval '3 days') RETURNING id INTO rx;
    INSERT INTO prescription_item (institution_id,prescription_id,medication_id,medication_name,dosage,frequency,duration,quantity,quantity_dispensed,unit_price)
    VALUES (h,rx,m_amox,'Amoxicillin 500 mg','1 capsule','3 times a day','7 days',21,21,4);
    INSERT INTO stock_movement (institution_id,medication_id,batch_id,type,quantity,reference_id,created_by)
    VALUES (h,m_amox,b_amox,'DISPENSE',21,rx,u_pharm);
    INSERT INTO invoice (institution_id,patient_id,encounter_id,status,total,paid,created_by) VALUES (h,pid[1],e,'PAID',354,354,u_cash) RETURNING id INTO inv;
    UPDATE invoice SET invoice_no = 'INV-'||lpad(inv::text,6,'0') WHERE id=inv;
    INSERT INTO invoice_item (institution_id,invoice_id,category,description,quantity,unit_price) VALUES
        (h,inv,'CONSULTATION','Consultation fee',1,150), (h,inv,'LAB','Lab: Hemoglobin',1,120), (h,inv,'PHARMACY','Medicine: Amoxicillin 500 mg',21,4);
    INSERT INTO payment (institution_id,invoice_id,amount,method,received_by,paid_at) VALUES (h,inv,354,'MOBILE_MONEY',u_cash,nowt-interval '3 days') RETURNING id INTO o;
    UPDATE payment SET receipt_no = 'RCP-'||lpad(o::text,6,'0') WHERE id=o;

    -- finished consultation 2 (billed, not yet paid)
    INSERT INTO encounter (institution_id,patient_id,doctor_id,status,visit_date,chief_complaint,diagnosis,completed_at,created_by,billing_status)
    VALUES (h,pid[3],u_doc,'COMPLETED',nowt-interval '1 day','Thirst and tiredness','Type 2 diabetes (follow-up)',nowt-interval '1 day',u_doc,'BILLED') RETURNING id INTO e;
    INSERT INTO lab_order (institution_id,encounter_id,patient_id,test_id,test_name,price,priority,status,ordered_by,ordered_at,collected_at,collected_by)
    VALUES (h,e,pid[3],t_glu,'Fasting blood glucose',90,'ROUTINE','COMPLETED',u_doc,nowt-interval '1 day',nowt-interval '1 day',u_lab) RETURNING id INTO o;
    INSERT INTO lab_result (institution_id,lab_order_id,result_value,unit,reference_range,flag,technician_id,resulted_at)
    VALUES (h,o,'168','mg/dL','70 - 100','HIGH',u_lab,nowt-interval '1 day');
    INSERT INTO invoice (institution_id,patient_id,encounter_id,status,total,paid,created_by) VALUES (h,pid[3],e,'UNPAID',240,0,u_cash) RETURNING id INTO inv;
    UPDATE invoice SET invoice_no = 'INV-'||lpad(inv::text,6,'0') WHERE id=inv;
    INSERT INTO invoice_item (institution_id,invoice_id,category,description,quantity,unit_price) VALUES
        (h,inv,'CONSULTATION','Consultation fee',1,150), (h,inv,'LAB','Lab: Fasting blood glucose',1,90);

    -- finished consultation 3: waiting to be billed, prescription waiting at the pharmacy
    INSERT INTO encounter (institution_id,patient_id,doctor_id,status,visit_date,chief_complaint,diagnosis,completed_at,created_by)
    VALUES (h,pid[2],u_doc,'COMPLETED',nowt-interval '2 hours','Headache','Tension headache',nowt-interval '1 hour',u_doc) RETURNING id INTO e;
    INSERT INTO prescription (institution_id,encounter_id,patient_id,doctor_id,status,prescribed_at)
    VALUES (h,e,pid[2],u_doc,'PENDING',nowt-interval '1 hour') RETURNING id INTO rx;
    INSERT INTO prescription_item (institution_id,prescription_id,medication_id,medication_name,dosage,frequency,duration,quantity,unit_price)
    VALUES (h,rx,m_para,'Paracetamol 500 mg','1-2 tablets','every 8 hours','3 days',12,1.5);

    -- open consultation with a lab order waiting for the technician
    INSERT INTO encounter (institution_id,patient_id,doctor_id,status,visit_date,chief_complaint,created_by)
    VALUES (h,pid[6],u_doc,'OPEN',nowt-interval '30 min','Fever and chills',u_doc) RETURNING id INTO e;
    INSERT INTO lab_order (institution_id,encounter_id,patient_id,test_id,test_name,price,priority,status,ordered_by,ordered_at)
    VALUES (h,e,pid[6],t_mal,'Malaria blood film',80,'URGENT','ORDERED',u_doc,nowt-interval '20 min');

    -- appointments today and tomorrow
    INSERT INTO appointment (institution_id,patient_id,doctor_id,scheduled_at,end_at,duration_minutes,status,reason,created_by) VALUES
        (h,pid[5],u_doc,today+time '14:00',today+time '14:30',30,'SCHEDULED','Check-up',u_rec),
        (h,pid[4],u_doc2,today+time '15:00',today+time '15:30',30,'SCHEDULED','Child vaccination advice',u_rec),
        (h,pid[8],u_doc,today+1+time '09:00',today+1+time '09:30',30,'SCHEDULED','Blood pressure review',u_rec),
        (c,shared_clinic,u_cdoc,today+1+time '10:00',today+1+time '10:30',30,'SCHEDULED','Second opinion',u_cadmin);

    -- today's queue
    INSERT INTO queue_entry (institution_id,patient_id,department_id,doctor_id,queue_date,ticket_number,priority,status,reason,created_by) VALUES
        (h,pid[7],d_opd,u_doc,today,1,'NORMAL','WAITING','Stomach pain',u_rec),
        (h,pid[8],d_opd,u_doc,today,2,'EMERGENCY','WAITING','Chest discomfort',u_rec),
        (h,pid[4],d_ped,u_doc2,today,1,'NORMAL','WAITING','Cough',u_rec);
    INSERT INTO queue_counter VALUES (h,d_opd,today,2), (h,d_ped,today,1);

    -- record sharing: the clinic is waiting for the patient's approval
    INSERT INTO access_request (global_patient_id,institution_id,requested_by,purpose,scopes,duration_hours,source,status,requested_at)
    VALUES (shared_gid,c,u_cdoc,'Review previous diagnoses and results','DIAGNOSES,LAB_RESULTS,PRESCRIPTIONS',72,'REQUEST','PENDING',nowt);

    -- referral from the hospital to the clinic, waiting for an answer
    INSERT INTO referral (institution_id,encounter_id,patient_id,global_patient_id,to_institution_id,specialty,reason,attachments,urgency,status,referred_by)
    SELECT h,x.id,x.patient_id,pt.global_patient_id,c,'Internal medicine','Diabetes follow-up closer to family','DIAGNOSES,LAB_RESULTS','ROUTINE','PENDING',u_doc
    FROM encounter x JOIN patient pt ON pt.id=x.patient_id WHERE x.institution_id=h AND x.patient_id=pid[3] LIMIT 1;

    RAISE NOTICE 'Demo data created.';
END
$seed$;

-- 審査支払機関の通知（UC-073）
ALTER TABLE review_notice ADD COLUMN content_hash varchar(64) NOT NULL;
ALTER TABLE review_notice ADD COLUMN paid_amount numeric(12, 2);
CREATE UNIQUE INDEX ON review_notice (medical_institution_id, content_hash);
CREATE INDEX ON review_notice (medical_institution_id, claim_month);

ALTER TABLE review_adjustment ADD COLUMN new_symbol varchar(50);
ALTER TABLE review_adjustment ADD COLUMN new_number varchar(50);
ALTER TABLE review_adjustment ADD COLUMN insurer_changed_on date;
ALTER TABLE review_adjustment ADD COLUMN is_insurance_confirmed boolean NOT NULL;
ALTER TABLE review_adjustment ADD COLUMN patient_number varchar(20);
ALTER TABLE review_adjustment ADD COLUMN patient_name varchar(100) NOT NULL;
ALTER TABLE review_adjustment ADD COLUMN treatment_month varchar(7) NOT NULL;
ALTER TABLE review_adjustment ADD COLUMN scope varchar(10) NOT NULL CHECK (scope IN ('外来', '入院'));
ALTER TABLE review_adjustment ADD COLUMN item_name varchar(200);
ALTER TABLE review_adjustment ADD COLUMN doctor_id bigint REFERENCES staff (id);
CREATE INDEX ON review_adjustment (doctor_id);

ALTER TABLE reassessment_request ADD COLUMN review_adjustment_id bigint REFERENCES review_adjustment (id);
CREATE INDEX ON reassessment_request (review_adjustment_id);

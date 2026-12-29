-- 施設基準の届出（UC-056、BR-143、BR-145）
ALTER TABLE facility_criterion ADD COLUMN form_number varchar(20);
ALTER TABLE facility_standard
    ADD COLUMN covered_notations    varchar(500),
    ADD COLUMN previous_standard_id bigint REFERENCES facility_standard (id),
    ADD COLUMN submitted_on         date,
    ADD COLUMN returned_reason      varchar(500),
    ADD COLUMN copy_storage_key     varchar(500);
CREATE INDEX ON facility_standard (previous_standard_id);

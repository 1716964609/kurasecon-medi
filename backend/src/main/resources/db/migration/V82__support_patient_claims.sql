-- 患者が受け取りを病院に任せたときの委任状（UC-086 A3）
ALTER TABLE accident_statement ADD COLUMN mandate_file_id bigint REFERENCES patient_file (id);
ALTER TABLE accident_statement ADD CHECK ((purpose = '委任による請求') = (mandate_file_id IS NOT NULL));
CREATE INDEX ON accident_statement (mandate_file_id);

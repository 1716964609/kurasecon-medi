-- DPC の定義表と照らし合わせる区分番号と、包括の区分（UC-063）
ALTER TABLE medical_procedure_master ADD COLUMN section_code varchar(20);
ALTER TABLE medical_procedure_master ADD COLUMN is_dpc_bundled boolean;
CREATE INDEX ON dpc_definition (effective_from, major_code);
CREATE INDEX ON dpc_definition (effective_from, kind, code);
CREATE INDEX ON dpc_classification (substring(code, 1, 6));
CREATE UNIQUE INDEX ON dpc_coding (hospitalization_id);
CREATE UNIQUE INDEX ON dpc_monthly_amount (dpc_coding_id, year_month);

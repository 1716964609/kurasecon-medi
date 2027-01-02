-- 割合を掛ける区分は、範囲、番号、除くものでも書く（UC-004、UC-058、BR-529）。麻酔や手術の通則の加算は、対象の区分が多い
ALTER TABLE medical_procedure_master ALTER COLUMN rate_sections TYPE varchar(1000);

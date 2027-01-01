-- 所定点数から決まった点数を引く減算（入院料の通則など、BR-504）
ALTER TABLE medical_procedure_master DROP CONSTRAINT medical_procedure_master_point_type_check;
ALTER TABLE medical_procedure_master ADD CONSTRAINT medical_procedure_master_point_type_check
    CHECK (point_type IN ('点数', '金額', '割合加算', '割合減算', '減点'));

-- 看護必要度の評価票の種類と、割合指数に使う救急搬送の受入件数（UC-054、BR-138、BR-139）
ALTER TABLE facility_standard ADD COLUMN nursing_need_type varchar(1) CHECK (nursing_need_type IN ('Ⅰ', 'Ⅱ'));
ALTER TABLE medical_institution ADD COLUMN annual_ambulance_count integer CHECK (annual_ambulance_count BETWEEN 0 AND 999999);
CREATE UNIQUE INDEX ON facility_criterion_result (facility_criterion_id, COALESCE(ward_id, 0), medical_institution_id, year_month);

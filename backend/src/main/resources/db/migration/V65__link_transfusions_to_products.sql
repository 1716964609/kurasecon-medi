-- 輸血の製剤を、採用薬の血液製剤から選ぶ（UC-044 BR-264）。古いオーダーは、どの製剤か決められないので空にする
ALTER TABLE transfusion_order_detail ADD COLUMN facility_medicine_id bigint REFERENCES facility_medicine (id);
CREATE INDEX ON transfusion_order_detail (facility_medicine_id);

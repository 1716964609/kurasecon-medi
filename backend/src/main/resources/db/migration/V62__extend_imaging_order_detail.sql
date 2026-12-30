-- 照射オーダーで選ぶ装置と部位、方向、枚数、造影（UC-040 BR-257、BR-258）。前からあるオーダーは空のまま残す
ALTER TABLE imaging_order_detail
    ADD COLUMN imaging_device_id    bigint        REFERENCES imaging_device (id),
    ADD COLUMN body_part_option_id  bigint        REFERENCES imaging_option (id),
    ADD COLUMN directions           varchar(200),
    ADD COLUMN image_count          integer       CHECK (image_count BETWEEN 1 AND 99),
    ADD COLUMN contrast_method      varchar(20)   CHECK (contrast_method IN ('点滴注射', '動脈注射', '注腸', 'その他の注入', '嚥下造影', '手技なし')),
    ADD COLUMN contrast_medicine_id bigint        REFERENCES facility_medicine (id),
    ADD COLUMN contrast_quantity    numeric(10,3) CHECK (contrast_quantity BETWEEN 0 AND 999999),
    ADD CHECK ((contrast_medicine_id IS NULL) = (contrast_quantity IS NULL));
CREATE INDEX ON imaging_order_detail (imaging_device_id);
CREATE INDEX ON imaging_order_detail (body_part_option_id);
CREATE INDEX ON imaging_order_detail (contrast_medicine_id);

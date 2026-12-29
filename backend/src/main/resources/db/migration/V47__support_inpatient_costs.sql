-- 入院費用の毎日の取り込み（UC-064）。入院の会計の表には、まだ何も書いていない
ALTER TABLE calculation_item
    ADD COLUMN meal_fee_id bigint REFERENCES meal_fee (id),
    ADD COLUMN unit_price  numeric(10, 2) CHECK (unit_price BETWEEN 0 AND 9999999);
CREATE INDEX ON calculation_item (meal_fee_id);

-- 療養病床に入院する 65 歳以上の患者の、生活療養の食事
ALTER TABLE meal_fee DROP CONSTRAINT meal_fee_kind_check;
ALTER TABLE meal_fee ADD CONSTRAINT meal_fee_kind_check CHECK (kind IN ('食事（Ⅰ）', '食事（Ⅰ）流動食のみ', '食事（Ⅱ）', '食事（Ⅱ）流動食のみ', '特別食', '食堂', '温度・照明・給水',
    '生活療養（Ⅰ）', '生活療養（Ⅰ）流動食のみ', '生活療養（Ⅱ）'));

-- 一つの算定単位の、ある日の回数は一つだけ
CREATE UNIQUE INDEX ON calculation_daily_count (calculation_unit_id, service_date);
-- 取り込みの依頼を、患者と日付で探す
CREATE INDEX ON cost_sync_request (patient_id, target_to);
CREATE INDEX ON calculation_history (patient_id, calculated_on);

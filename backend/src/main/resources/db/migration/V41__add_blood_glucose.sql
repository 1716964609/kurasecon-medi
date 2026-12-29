-- 血糖（UC-030、BR-251）。正常範囲の初期値は持たない
ALTER TABLE measurement_item ADD COLUMN accepts_out_of_range boolean NOT NULL DEFAULT false;
ALTER TABLE measurement_item ALTER COLUMN accepts_out_of_range DROP DEFAULT;

-- すでにある医療機関の「バイタルサイン」にも足す。自分で数字の「血糖」を足していた医療機関では、それを標準の項目として使う
ALTER TABLE measurement_category NO FORCE ROW LEVEL SECURITY;
ALTER TABLE measurement_item NO FORCE ROW LEVEL SECURITY;
UPDATE measurement_item i SET accepts_out_of_range = true
FROM measurement_category c
WHERE c.id = i.measurement_category_id AND c.is_standard AND c.name = 'バイタルサイン' AND i.name = '血糖' AND i.input_type = '数字' AND i.abolished_on IS NULL;
INSERT INTO measurement_item (measurement_category_id, name, input_type, unit, decimal_places, accepts_out_of_range, is_visible_by_default, is_required)
SELECT c.id, '血糖', '数字', 'mg/dL', 0, true, true, false
FROM measurement_category c
WHERE c.is_standard AND c.name = 'バイタルサイン'
  AND NOT EXISTS (SELECT 1 FROM measurement_item i WHERE i.measurement_category_id = c.id AND i.accepts_out_of_range);
ALTER TABLE measurement_category FORCE ROW LEVEL SECURITY;
ALTER TABLE measurement_item FORCE ROW LEVEL SECURITY;

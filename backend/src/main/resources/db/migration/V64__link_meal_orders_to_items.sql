-- 食事オーダーの五つの項目を、食事の項目のマスターから選ぶ（UC-042 BR-263）
ALTER TABLE meal_order_detail
    ADD COLUMN diet_item_id   bigint REFERENCES meal_item (id),
    ADD COLUMN staple_item_id bigint REFERENCES meal_item (id),
    ADD COLUMN side_item_id   bigint REFERENCES meal_item (id),
    ADD COLUMN tube_item_id   bigint REFERENCES meal_item (id),
    ADD COLUMN drink_item_id  bigint REFERENCES meal_item (id);
CREATE INDEX ON meal_order_detail (diet_item_id);
CREATE INDEX ON meal_order_detail (staple_item_id);
CREATE INDEX ON meal_order_detail (side_item_id);
CREATE INDEX ON meal_order_detail (tube_item_id);
CREATE INDEX ON meal_order_detail (drink_item_id);

-- いまある文字の内容を移す。FORCE のままでは、医療機関を選んでいないこの処理から行が見えない
ALTER TABLE patient NO FORCE ROW LEVEL SECURITY;
ALTER TABLE orders NO FORCE ROW LEVEL SECURITY;
ALTER TABLE meal_order_detail NO FORCE ROW LEVEL SECURITY;
ALTER TABLE meal_item NO FORCE ROW LEVEL SECURITY;

CREATE TEMPORARY TABLE old_meal ON COMMIT DROP AS
SELECT d.id AS detail_id, p.medical_institution_id, c.category, c.name
FROM meal_order_detail d
JOIN orders o ON o.id = d.order_id
JOIN patient p ON p.id = o.patient_id
CROSS JOIN LATERAL (VALUES ('治療食', d.diet_type), ('主食', d.staple_food), ('副食', d.side_dish), ('経管食', d.tube_feeding), ('飲料', d.drink)) AS c (category, name)
WHERE c.name IS NOT NULL;

-- 同じ区分と名称の項目がなければ作る。特別食加算の対象かどうかは文字から決められないので、対象にしない
INSERT INTO meal_item (medical_institution_id, category, name, is_none, is_special_diet, display_order)
SELECT DISTINCT m.medical_institution_id, m.category, m.name, false, false, 9999 FROM old_meal m
WHERE NOT EXISTS (SELECT 1 FROM meal_item i WHERE i.medical_institution_id = m.medical_institution_id AND i.category = m.category AND i.name = m.name);

WITH linked AS (
    SELECT m.detail_id, m.category, min(i.id) AS item_id
    FROM old_meal m JOIN meal_item i ON i.medical_institution_id = m.medical_institution_id AND i.category = m.category AND i.name = m.name
    GROUP BY m.detail_id, m.category
), items AS (
    SELECT detail_id,
        max(item_id) FILTER (WHERE category = '治療食') AS diet, max(item_id) FILTER (WHERE category = '主食') AS staple, max(item_id) FILTER (WHERE category = '副食') AS side,
        max(item_id) FILTER (WHERE category = '経管食') AS tube, max(item_id) FILTER (WHERE category = '飲料') AS drink
    FROM linked GROUP BY detail_id
)
UPDATE meal_order_detail d
SET diet_item_id = i.diet, staple_item_id = i.staple, side_item_id = i.side, tube_item_id = i.tube, drink_item_id = i.drink
FROM items i WHERE i.detail_id = d.id;

ALTER TABLE patient FORCE ROW LEVEL SECURITY;
ALTER TABLE orders FORCE ROW LEVEL SECURITY;
ALTER TABLE meal_order_detail FORCE ROW LEVEL SECURITY;
ALTER TABLE meal_item FORCE ROW LEVEL SECURITY;

-- 文字の列を消すと、「一つ以上」の CHECK も一緒に消えるので、新しい列で作り直す
ALTER TABLE meal_order_detail
    DROP COLUMN diet_type,
    DROP COLUMN staple_food,
    DROP COLUMN side_dish,
    DROP COLUMN tube_feeding,
    DROP COLUMN drink,
    ADD CHECK (num_nonnulls(staple_item_id, side_item_id, tube_item_id, drink_item_id) >= 1);

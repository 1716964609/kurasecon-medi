-- 療養病棟入院基本料で見る二つの医療区分（UC-030、BR-522）。前からある「医療区分」は、そのまま残す
ALTER TABLE measurement_category NO FORCE ROW LEVEL SECURITY;
ALTER TABLE measurement_item NO FORCE ROW LEVEL SECURITY;
ALTER TABLE measurement_item_option NO FORCE ROW LEVEL SECURITY;
INSERT INTO measurement_item (measurement_category_id, name, input_type, is_visible_by_default, is_required, accepts_out_of_range)
SELECT c.id, n.name, '単一選択', true, false, false
FROM measurement_category c CROSS JOIN (VALUES (1, '医療区分（疾患・状態）'), (2, '医療区分（処置等）')) AS n (position, name)
WHERE c.is_standard AND c.name = 'ADL と医療区分'
  AND NOT EXISTS (SELECT 1 FROM measurement_item i WHERE i.measurement_category_id = c.id AND i.name = n.name)
ORDER BY c.id, n.position;
INSERT INTO measurement_item_option (measurement_item_id, label)
SELECT i.id, grade::varchar
FROM measurement_item i JOIN measurement_category c ON c.id = i.measurement_category_id CROSS JOIN generate_series(1, 3) AS grade
WHERE c.is_standard AND c.name = 'ADL と医療区分' AND i.name IN ('医療区分（疾患・状態）', '医療区分（処置等）')
  AND NOT EXISTS (SELECT 1 FROM measurement_item_option o WHERE o.measurement_item_id = i.id)
ORDER BY i.id, grade;
ALTER TABLE measurement_category FORCE ROW LEVEL SECURITY;
ALTER TABLE measurement_item FORCE ROW LEVEL SECURITY;
ALTER TABLE measurement_item_option FORCE ROW LEVEL SECURITY;

-- 氏名の空白をそろえる（UC-014 BR-490）。前後の空白を取り、続いた空白は 1 個にする。漢字か仮名が入っていれば全角、なければ半角にする。
-- アプリの PersonNames.tidy と同じ決まり
CREATE FUNCTION tidy_person_name(value text) RETURNS text LANGUAGE sql IMMUTABLE STRICT
RETURN regexp_replace(
    regexp_replace(value, '^[\s\u00A0\u3000]+|[\s\u00A0\u3000]+$', '', 'g'), '[\s\u00A0\u3000]+',
    CASE WHEN value ~ '[\u3005\u3007\u3041-\u30FA\u30FC-\u30FF\u31F0-\u31FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF\uFF66-\uFF9F\U00020000-\U0003FFFF]' THEN E'\u3000' ELSE ' ' END, 'g');

-- FORCE のままでは、医療機関を選んでいないこの処理から行が見えない
ALTER TABLE patient NO FORCE ROW LEVEL SECURITY;
ALTER TABLE patient_name NO FORCE ROW LEVEL SECURITY;
UPDATE patient SET name = tidy_person_name(name), kana = tidy_person_name(kana), former_name = nullif(tidy_person_name(former_name), '')
WHERE (name, kana) <> (tidy_person_name(name), tidy_person_name(kana)) OR former_name <> tidy_person_name(former_name);
-- そろえると同じ患者のほかの行と重なる表記は、確かめた記録を消さないように、そのまま残す
UPDATE patient_name n SET name = tidy_person_name(n.name)
WHERE n.name <> tidy_person_name(n.name) AND NOT EXISTS (
    SELECT 1 FROM patient_name o WHERE o.patient_id = n.patient_id AND o.kind = n.kind AND o.id <> n.id
        AND (o.name = tidy_person_name(n.name) OR (o.id < n.id AND tidy_person_name(o.name) = tidy_person_name(n.name)))
);
ALTER TABLE patient FORCE ROW LEVEL SECURITY;
ALTER TABLE patient_name FORCE ROW LEVEL SECURITY;
DROP FUNCTION tidy_person_name(text);

-- 数字だけの患者番号のうち、いちばん大きいものを、すべての患者を読まずに見つける（BR-489）
CREATE INDEX ON patient (medical_institution_id, (patient_number::numeric) DESC) WHERE patient_number ~ '^[0-9]+$';

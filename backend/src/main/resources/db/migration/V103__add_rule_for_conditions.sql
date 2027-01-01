-- 自動では付けないが、算定するときに満たしていなければ知らせるルール（BR-500）。使える値を足すだけにする
ALTER TABLE calculation_rule DROP CONSTRAINT calculation_rule_rule_type_check;
ALTER TABLE calculation_rule ADD CONSTRAINT calculation_rule_rule_type_check
    CHECK (rule_type IN ('加算', '包括', '背反', '算定回数', '施設基準', '病名', '年齢', '読み替え', '準用', '割合', '時間帯', '主たるもの', '建物の人数', '範囲の包括', '条件'));

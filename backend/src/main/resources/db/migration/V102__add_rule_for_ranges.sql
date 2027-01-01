-- 区分番号の範囲で包括するルール（BR-497）と、まとめの点数（BR-497）、回数の上限（BR-498）で点数に入れない項目。使える値を足すだけにする
ALTER TABLE calculation_rule DROP CONSTRAINT calculation_rule_rule_type_check;
ALTER TABLE calculation_rule ADD CONSTRAINT calculation_rule_rule_type_check
    CHECK (rule_type IN ('加算', '包括', '背反', '算定回数', '施設基準', '病名', '年齢', '読み替え', '準用', '割合', '時間帯', '主たるもの', '建物の人数', '範囲の包括'));
ALTER TABLE calculation_item DROP CONSTRAINT calculation_item_bundled_by_check;
ALTER TABLE calculation_item ADD CONSTRAINT calculation_item_bundled_by_check
    CHECK (bundled_by IN ('入院料', 'DPC', '管理料', '手術', 'なし', 'まとめ', '回数の上限'));

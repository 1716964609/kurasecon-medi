-- UC-043：麻酔などの実施時間（分）。時間で増える加算を計算する（BR-528）
ALTER TABLE accounting_request_item ADD COLUMN minutes integer CHECK (minutes BETWEEN 1 AND 2880);

-- 割合の加算を掛ける区分。「,」で並べる。空なら、その項目と同じ区分（BR-529）
ALTER TABLE medical_procedure_master ADD COLUMN rate_sections varchar(200);

ALTER TABLE calculation_rule DROP CONSTRAINT calculation_rule_rule_type_check;
ALTER TABLE calculation_rule ADD CONSTRAINT calculation_rule_rule_type_check
    CHECK (rule_type IN ('加算', '包括', '背反', '算定回数', '施設基準', '病名', '年齢', '読み替え', '準用', '割合', '時間帯', '主たるもの', '建物の人数', '範囲の包括', '条件', '時間の加算'));

-- 撮影の年齢の加算（BR-266、BR-267）
ALTER TABLE order_cost_rule DROP CONSTRAINT order_cost_rule_role_check;
ALTER TABLE order_cost_rule ADD CONSTRAINT order_cost_rule_role_check CHECK (
    CASE order_kind
        WHEN '照射' THEN role IN ('透視診断', '写真診断', '撮影', '造影剤注入手技', '造影剤使用加算', '年齢の加算', '電子画像管理加算', 'コンピューター断層診断')
        WHEN '輸血' THEN role = '輸血料'
        ELSE role IN ('リハビリの加算', '起算日のコメント', '状態のコメント')
    END);

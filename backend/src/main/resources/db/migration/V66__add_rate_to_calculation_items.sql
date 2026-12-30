-- 項目ごとに点数へ掛ける割合（UC-058 BR-266、BR-267）。職員が外せるように、点数ではなく割合を残す
ALTER TABLE calculation_item ADD COLUMN rate_percent integer CHECK (rate_percent BETWEEN 1 AND 100);

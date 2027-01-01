-- 依頼のもとになった問題を、文が変わっても見つけられるように、手がかりの文字列を残す（UC-092 A6）
ALTER TABLE calculation_inquiry ADD COLUMN hint_key varchar(300);

-- 前からある依頼は、もとになった手がかりから写す。FORCE のままでは、医療機関を選んでいないこの処理から行が見えない
ALTER TABLE calculation_inquiry NO FORCE ROW LEVEL SECURITY;
ALTER TABLE calculation_hint NO FORCE ROW LEVEL SECURITY;
UPDATE calculation_inquiry i SET hint_key = h.hint_key FROM calculation_hint h WHERE h.id = i.calculation_hint_id;
ALTER TABLE calculation_inquiry FORCE ROW LEVEL SECURITY;
ALTER TABLE calculation_hint FORCE ROW LEVEL SECURITY;

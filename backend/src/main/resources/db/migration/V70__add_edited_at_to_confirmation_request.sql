-- 確認の依頼に、職員が最後に変更した日時を持たせる（BR-275）。前からある傷病名の依頼では、分からないので空のまま
ALTER TABLE confirmation_request ADD COLUMN edited_at timestamptz;

-- FORCE のままでは、医療機関を選んでいないこの処理から行が見えず、直せない
ALTER TABLE confirmation_request NO FORCE ROW LEVEL SECURITY;
ALTER TABLE clinical_document_revision NO FORCE ROW LEVEL SECURITY;
UPDATE confirmation_request c SET edited_at = (
    SELECT max(r.edited_at) FROM clinical_document_revision r
    WHERE r.clinical_document_id = c.clinical_document_id AND r.edited_by = c.requested_by AND (c.decided_at IS NULL OR r.edited_at <= c.decided_at)
) WHERE c.clinical_document_id IS NOT NULL;
ALTER TABLE confirmation_request FORCE ROW LEVEL SECURITY;
ALTER TABLE clinical_document_revision FORCE ROW LEVEL SECURITY;

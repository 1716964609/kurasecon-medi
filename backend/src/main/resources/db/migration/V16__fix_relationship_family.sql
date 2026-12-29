-- V5 の「家属」は「家族」の誤り。登録済みの行も直す
ALTER TABLE patient_health_insurance DROP CONSTRAINT patient_health_insurance_relationship_check;

-- FORCE のままでは、医療機関を選んでいないこの処理から行が見えず、直せない
ALTER TABLE patient_health_insurance NO FORCE ROW LEVEL SECURITY;
UPDATE patient_health_insurance SET relationship = '家族' WHERE relationship = '家属';
ALTER TABLE patient_health_insurance FORCE ROW LEVEL SECURITY;

ALTER TABLE patient_health_insurance
    ADD CONSTRAINT patient_health_insurance_relationship_check CHECK (relationship IN ('本人', '家族'));

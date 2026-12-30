-- 資格を確認できないときの請求（UC-018 BR-255）
ALTER TABLE qualification_declaration
    ADD COLUMN insurance_kind     varchar(20) CHECK (insurance_kind IN ('社保', '国保', '後期', 'その他', 'わからない')),
    ADD COLUMN employer_name      varchar(200),
    ADD COLUMN address            varchar(1000),
    ADD COLUMN phone              varchar(50),
    ADD COLUMN contacted_on       date,
    -- 請求のために登録した、仮の保険
    ADD COLUMN claim_insurance_id bigint REFERENCES patient_health_insurance (id);
CREATE INDEX ON qualification_declaration (claim_insurance_id);

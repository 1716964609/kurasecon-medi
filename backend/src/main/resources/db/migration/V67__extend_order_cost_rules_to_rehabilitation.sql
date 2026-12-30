-- リハビリの加算と選択式コメントも、オーダーと診療行為の対応で決める（UC-064 BR-269）
ALTER TABLE order_cost_rule
    ALTER COLUMN medical_procedure_master_id DROP NOT NULL,
    ADD COLUMN comment_master_id bigint REFERENCES comment_master (id),
    DROP CONSTRAINT order_cost_rule_order_kind_check,
    DROP CONSTRAINT order_cost_rule_role_check,
    DROP CONSTRAINT order_cost_rule_quantity_basis_check,
    DROP CONSTRAINT order_cost_rule_check,
    DROP CONSTRAINT order_cost_rule_check1;
ALTER TABLE order_cost_rule
    ADD CONSTRAINT order_cost_rule_order_kind_check CHECK (order_kind IN ('照射', '輸血', 'リハビリ')),
    ADD CONSTRAINT order_cost_rule_role_check CHECK (
        CASE order_kind
            WHEN '照射' THEN role IN ('透視診断', '写真診断', '撮影', '造影剤注入手技', '造影剤使用加算', '電子画像管理加算', 'コンピューター断層診断')
            WHEN '輸血' THEN role = '輸血料'
            ELSE role IN ('リハビリの加算', '起算日のコメント', '状態のコメント')
        END),
    ADD CONSTRAINT order_cost_rule_quantity_basis_check CHECK (
        CASE
            WHEN order_kind = '輸血' THEN quantity_basis IN ('輸血量の最初の200mL', '輸血量の残り')
            WHEN role = 'リハビリの加算' THEN quantity_basis = '単位数'
            WHEN order_kind = 'リハビリ' THEN quantity_basis = '1回'
            ELSE quantity_basis IN ('1回', '枚数')
        END),
    -- 行為かコメントの、どちらか一つだけを指す
    ADD CONSTRAINT order_cost_rule_target_check CHECK (
        (comment_master_id IS NOT NULL) = (role IN ('起算日のコメント', '状態のコメント')) AND (medical_procedure_master_id IS NULL) = (comment_master_id IS NOT NULL));
CREATE INDEX ON order_cost_rule (comment_master_id);

-- 外来会計の算定（UC-058）。会計の表には、まだ何も書いていない
ALTER TABLE session_accounting ADD COLUMN visit_kind varchar(10) NOT NULL CHECK (visit_kind IN ('初診', '再診', 'なし'));
ALTER TABLE calculation_unit
    ADD COLUMN times  integer NOT NULL CHECK (times BETWEEN 1 AND 999),
    ADD COLUMN points integer NOT NULL;
ALTER TABLE calculation_item ADD COLUMN origin varchar(10) NOT NULL CHECK (origin IN ('取り込み', '自動', '手動'));
-- オーダーから、それを取り込んだ記録を探す
CREATE INDEX ON cost_invocation (source_id, source_kind);

-- 同じ日の、他の診療科のオーダーを取り込まない（UC-027 A5）
ALTER TABLE cost_invocation ADD COLUMN declined_session_id bigint REFERENCES session (id);
CREATE INDEX ON cost_invocation (declined_session_id);

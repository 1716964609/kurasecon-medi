-- 保留中のレセプトの一覧（UC-070）
CREATE INDEX ON receipt (patient_id, treatment_month) WHERE status IN ('請求保留', 'システム保留');

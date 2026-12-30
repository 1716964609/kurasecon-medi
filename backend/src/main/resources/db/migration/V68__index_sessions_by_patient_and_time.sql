-- 患者ごとの外来の受付（UC-027、UC-028）。新しい順に、件数を限って読む
CREATE INDEX ON session (patient_id, scheduled_at, id);

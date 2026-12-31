-- 事故の治療の終わりと一緒に付けた転帰を、別に付けた転帰と見分ける（UC-089 A6）
ALTER TABLE patient_disease ADD COLUMN is_ended_with_accident boolean NOT NULL DEFAULT false;

-- 前からある病名では、事故の終わりと転帰も日付も同じものを、一緒に付けたとみなす
ALTER TABLE patient_disease NO FORCE ROW LEVEL SECURITY;
ALTER TABLE patient_traffic_accident NO FORCE ROW LEVEL SECURITY;

UPDATE patient_disease d SET is_ended_with_accident = true
FROM patient_traffic_accident a
WHERE a.id = d.patient_traffic_accident_id AND d.outcome = a.status AND d.end_date = a.ended_on;

ALTER TABLE patient_disease FORCE ROW LEVEL SECURITY;
ALTER TABLE patient_traffic_accident FORCE ROW LEVEL SECURITY;

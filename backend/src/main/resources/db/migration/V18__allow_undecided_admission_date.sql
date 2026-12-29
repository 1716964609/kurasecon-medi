-- 入院日が決まっていない予定では、病棟と診療科だけを先に登録する（UC-023 A1）
ALTER TABLE hospitalization_location ALTER COLUMN moved_at DROP NOT NULL;
ALTER TABLE hospitalization_location ADD CHECK (NOT is_completed OR (moved_at IS NOT NULL AND room_id IS NOT NULL));

-- 転科も、完了するまでは診療科を変えない（UC-024、BR-053）
ALTER TABLE hospitalization_department ALTER COLUMN start_date DROP NOT NULL;
ALTER TABLE hospitalization_department ADD COLUMN is_completed boolean NOT NULL DEFAULT true;
ALTER TABLE hospitalization_department ALTER COLUMN is_completed DROP DEFAULT;
ALTER TABLE hospitalization_department ADD CHECK (NOT is_completed OR start_date IS NOT NULL);

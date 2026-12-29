-- 実施者の認証の時刻（NFR-016）と、予定超過の印を付けるまでの分（BR-126）
ALTER TABLE staff ADD COLUMN performer_verified_at timestamptz;
ALTER TABLE medical_institution ADD COLUMN overdue_after_minutes integer CHECK (overdue_after_minutes BETWEEN 0 AND 1440);

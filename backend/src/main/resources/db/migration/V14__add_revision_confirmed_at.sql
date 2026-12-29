-- 同じ施行日に複数の版があるときは、最後に確定したものを使う（SCORE_TABLE_REVISION の Constraints）
ALTER TABLE score_table_revision ADD COLUMN confirmed_at timestamptz;

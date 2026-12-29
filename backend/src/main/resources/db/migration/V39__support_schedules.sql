-- 決まった日時の仕事（UC-055 の毎月 1 日、UC-064 の毎日 3 時）を、すべての医療機関のキューに入れる
-- キューを動かす処理だけは、どの医療機関があるかを知る必要がある
CREATE POLICY queue_worker ON medical_institution FOR SELECT USING (current_setting('app.queue_worker', true) = 'on');
-- 同じ仕事を二度入れないように調べる
CREATE INDEX ON job_queue (medical_institution_id, topic, target_id);

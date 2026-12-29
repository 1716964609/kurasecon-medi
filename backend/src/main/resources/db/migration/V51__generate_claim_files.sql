-- 請求ファイルの作成（UC-069）。裏側で作り、提出と受理の結果まで持つ
ALTER TABLE uke_file ALTER COLUMN storage_key DROP NOT NULL;
ALTER TABLE uke_file ADD COLUMN status varchar(10) NOT NULL DEFAULT '作成済' CHECK (status IN ('作成中', '作成済', '失敗', '提出済', '受理', '差戻し'));
ALTER TABLE uke_file ALTER COLUMN status DROP DEFAULT;
ALTER TABLE uke_file ADD COLUMN receipt_count integer NOT NULL DEFAULT 0 CHECK (receipt_count >= 0);
ALTER TABLE uke_file ADD COLUMN total_points bigint NOT NULL DEFAULT 0 CHECK (total_points >= 0);
ALTER TABLE uke_file ADD COLUMN submitted_at timestamptz;
ALTER TABLE uke_file ADD COLUMN result_message varchar(1000);
CREATE INDEX ON uke_file (medical_institution_id, claim_month);

ALTER TABLE uke_generation_error DROP CONSTRAINT uke_generation_error_kind_check;
ALTER TABLE uke_generation_error ADD CONSTRAINT uke_generation_error_kind_check
    CHECK (kind IN ('外来請求未確定', '入院請求未確定', '未取込オーダー', '入院保険組合せ未登録', '保険無効', '公費無効', '算定日なし', '必須コメントなし', '記録不可'));

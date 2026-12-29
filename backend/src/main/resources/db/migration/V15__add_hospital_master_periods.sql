-- 名称を変えても過去の表示が変わらないように、期間ごとに保存する（BR-018、NFR-035）
ALTER TABLE department ADD COLUMN valid_from date, ADD COLUMN valid_to date;
ALTER TABLE visit_purpose ADD COLUMN valid_from date, ADD COLUMN valid_to date;
ALTER TABLE payment_method ADD COLUMN valid_from date, ADD COLUMN valid_to date;

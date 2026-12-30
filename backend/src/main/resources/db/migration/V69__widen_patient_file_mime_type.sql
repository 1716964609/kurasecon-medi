-- Word（71 字）と Excel（65 字）の種類の名前が、50 字に入らなかった（BR-029）
ALTER TABLE patient_file ALTER COLUMN mime_type TYPE varchar(100);

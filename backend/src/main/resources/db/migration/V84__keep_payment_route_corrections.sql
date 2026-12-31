-- UC-088：開始日から置き換えた支払方法の、前の内容と理由を残す（BR-358）
ALTER TABLE accident_payment_route ADD COLUMN correction_note varchar(2000);

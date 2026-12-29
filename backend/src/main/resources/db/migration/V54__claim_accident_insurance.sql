-- 労災の請求（UC-072）
ALTER TABLE calculation_unit ADD COLUMN accident_site varchar(10) CHECK (accident_site IN ('四肢', '手'));

-- 退院で止めた食事を、退院の取消で元に戻すための印（BR-054、BR-108）
ALTER TABLE meal_order_detail ADD COLUMN is_ended_by_discharge boolean NOT NULL DEFAULT false;
ALTER TABLE meal_order_detail ALTER COLUMN is_ended_by_discharge DROP DEFAULT;

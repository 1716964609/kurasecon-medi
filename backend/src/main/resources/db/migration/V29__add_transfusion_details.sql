-- 輸血（UC-044）で足りない列
ALTER TABLE transfusion_order_detail ADD COLUMN scheduled_time varchar(5);
ALTER TABLE transfusion_order_detail ADD COLUMN emergency_reason varchar(500);
ALTER TABLE transfusion_order_detail ADD CHECK (NOT is_emergency OR emergency_reason IS NOT NULL);

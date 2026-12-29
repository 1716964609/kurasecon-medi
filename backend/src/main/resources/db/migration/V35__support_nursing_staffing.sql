-- 様式9（UC-053）。届け出た看護配置の区分と、月ごとに読むための索引
ALTER TABLE facility_standard ADD COLUMN nursing_ratio integer CHECK (nursing_ratio BETWEEN 1 AND 30);
CREATE INDEX ON nursing_shift_record (ward_id, starts_at);
CREATE INDEX ON nursing_shift_record (staff_id, starts_at);
CREATE UNIQUE INDEX ON ward_staffing_report (ward_id, year_month);

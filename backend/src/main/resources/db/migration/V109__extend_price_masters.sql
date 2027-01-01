-- 医薬品マスターと特定器材マスターに、本物の一覧にある列を足す（UC-004、BR-516、BR-517）。どれも、分からなければ空
ALTER TABLE medicine_master
    ADD COLUMN list_code  varchar(12),
    ADD COLUMN ingredient varchar(300);

-- 1 億円を超える薬がある
ALTER TABLE medicine_master DROP CONSTRAINT medicine_master_price_check;
ALTER TABLE medicine_master ALTER COLUMN price TYPE numeric(12, 2);
ALTER TABLE medicine_master ADD CONSTRAINT medicine_master_price_check CHECK (price BETWEEN 0 AND 9999999999);

-- 空なら金額
ALTER TABLE equipment_master
    ADD COLUMN price_type varchar(10) CHECK (price_type IN ('金額', '購入価格', '割合加算', '乗算割合'));

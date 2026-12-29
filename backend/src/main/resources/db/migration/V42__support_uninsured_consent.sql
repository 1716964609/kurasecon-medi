-- 保険外費用の同意（UC-057、BR-146）。uninsured_consent には、まだ何も書いていない
ALTER TABLE room ADD COLUMN area_per_bed numeric(5, 2) CHECK (area_per_bed BETWEEN 0 AND 999);
ALTER TABLE uninsured_consent
    ADD COLUMN room_id bigint REFERENCES room (id),
    ADD COLUMN amount  numeric(10, 2) NOT NULL CHECK (amount BETWEEN 0 AND 99999999);
CREATE INDEX ON uninsured_consent (room_id);

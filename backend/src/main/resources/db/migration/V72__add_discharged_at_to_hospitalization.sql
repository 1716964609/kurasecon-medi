-- 同じ日に退院と入院があるとき、病床が空いているかを時刻で判断する（BR-280）。前からある退院では、時刻が分からないので空のまま
ALTER TABLE hospitalization
    ADD COLUMN discharged_at timestamptz,
    ADD CHECK (discharged_at IS NULL OR (discharged_on IS NOT NULL AND (discharged_at AT TIME ZONE 'Asia/Tokyo')::date = discharged_on));

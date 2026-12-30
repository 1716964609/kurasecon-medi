-- 相手の医療機関が算定した内容（BR-055）。前からある受診では、減算の割合だけが残っていて内容は分からないので、空のまま
ALTER TABLE outside_visit
    ADD COLUMN includes_bundled_services boolean,
    ADD COLUMN includes_expensive_scan boolean,
    ADD COLUMN is_settled_by_agreement boolean,
    ADD CHECK (num_nulls(includes_bundled_services, includes_expensive_scan, is_settled_by_agreement) IN (0, 3));

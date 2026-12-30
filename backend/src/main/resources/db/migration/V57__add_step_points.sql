-- 数量に応じて点数が変わる診療行為のきざみ値（UC-004、国のマスターの項番 31～34）
ALTER TABLE medical_procedure_master
    ADD COLUMN step_from   integer        CHECK (step_from BETWEEN 0 AND 99999999),
    ADD COLUMN step_to     integer        CHECK (step_to BETWEEN 0 AND 99999999),
    ADD COLUMN step_size   integer        CHECK (step_size BETWEEN 1 AND 99999999),
    ADD COLUMN step_points numeric(10, 2) CHECK (step_points BETWEEN 0 AND 99999999),
    ADD CHECK (num_nonnulls(step_from, step_to, step_size, step_points) IN (0, 4)),
    ADD CHECK (step_to >= step_from);

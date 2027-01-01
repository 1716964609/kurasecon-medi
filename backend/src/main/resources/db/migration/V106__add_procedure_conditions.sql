-- 診療行為マスターに、計算と検査に使う列を足す（UC-004、BR-509～511）。どれも、分からなければ空
ALTER TABLE medical_procedure_master
    ADD COLUMN kana                         varchar(500),
    ADD COLUMN item_kind                    varchar(10) CHECK (item_kind IN ('基本', '加算', '通則加算', 'まとめ')),
    ADD COLUMN setting                      varchar(2)  CHECK (setting IN ('入院', '外来')),
    ADD COLUMN facility_kind                varchar(3)  CHECK (facility_kind IN ('病院', '診療所')),
    ADD COLUMN age_from                     varchar(10),
    ADD COLUMN age_to                       varchar(10),
    ADD COLUMN blocks_outpatient_management boolean,
    ADD COLUMN judgment_group               varchar(30),
    ADD COLUMN test_group                   varchar(20),
    ADD COLUMN needs_notification           boolean,
    ADD COLUMN facility_criterion           varchar(100);

-- 手で点数を入れる項目（購入価格から求めるものなど）
ALTER TABLE medical_procedure_master DROP CONSTRAINT medical_procedure_master_point_type_check;
ALTER TABLE medical_procedure_master ADD CONSTRAINT medical_procedure_master_point_type_check
    CHECK (point_type IN ('点数', '金額', '割合加算', '割合減算', '減点', '手入力'));

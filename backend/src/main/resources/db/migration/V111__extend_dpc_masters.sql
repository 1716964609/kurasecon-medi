-- UC-008、UC-063：DPC 電子点数表のすべてのシートを取り込めるようにする
ALTER TABLE dpc_classification
    ADD COLUMN treatment_values   varchar(10),
    ADD COLUMN is_fee_for_service boolean NOT NULL DEFAULT false;
-- 医科点数表で算定する分類には、入院日も点数もない
ALTER TABLE dpc_classification
    DROP CONSTRAINT dpc_classification_day_1_check,
    DROP CONSTRAINT dpc_classification_day_2_check,
    DROP CONSTRAINT dpc_classification_day_3_check,
    ADD CONSTRAINT dpc_classification_days_check CHECK (
        CASE WHEN is_fee_for_service THEN day_1 BETWEEN 0 AND 999 AND day_2 BETWEEN 0 AND 999 AND day_3 BETWEEN 0 AND 999
             ELSE day_1 BETWEEN 1 AND 999 AND day_2 BETWEEN 1 AND 999 AND day_3 BETWEEN 1 AND 999 END);

ALTER TABLE dpc_definition
    DROP CONSTRAINT dpc_definition_kind_check,
    ADD CONSTRAINT dpc_definition_kind_check CHECK (kind IN ('ICD', '病態等', '年齢等', '手術', '手術・処置等１', '手術・処置等２', '定義副傷病', '重症度等', '出来高')),
    ALTER COLUMN code TYPE varchar(100),
    ADD COLUMN priority integer,
    ADD COLUMN rule     text,
    ADD COLUMN note     varchar(300);

ALTER TABLE medical_procedure_master
    ADD COLUMN item_number varchar(20);

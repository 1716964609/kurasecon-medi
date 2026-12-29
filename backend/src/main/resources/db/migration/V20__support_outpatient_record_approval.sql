-- 外来診療録には、入院・看護・リハビリ・手術のような分類がない（UC-027）
ALTER TABLE clinical_document ALTER COLUMN clinical_document_type_id DROP NOT NULL;
ALTER TABLE clinical_document ADD CHECK (clinical_document_type_id IS NOT NULL OR session_id IS NOT NULL);
-- 1 回の外来受診の診療録は 1 件とする
CREATE UNIQUE INDEX ON clinical_document (session_id) WHERE clinical_document_type_id IS NULL AND status <> '削除済';

-- 医師が職員の変更を破棄したときに、変更前の内容へ戻す（UC-027 A4、UC-046 A1）
ALTER TABLE confirmation_request ADD COLUMN previous_content text;

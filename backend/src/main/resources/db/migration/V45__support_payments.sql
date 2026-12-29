-- 領収の取消と、病院ごとの帳票の初期設定（UC-061）
ALTER TABLE payment ADD COLUMN canceled_payment_id bigint UNIQUE REFERENCES payment (id);
ALTER TABLE medical_institution ADD COLUMN outpatient_documents varchar(200) NOT NULL DEFAULT '領収書、明細書、処方箋、薬剤情報、お薬手帳のシール';
ALTER TABLE medical_institution ALTER COLUMN outpatient_documents DROP DEFAULT;

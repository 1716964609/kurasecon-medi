-- 特別の料金がかかる薬の印（UC-060）。領収証と明細書では、薬名の後に「（類）」または「（選）」を付ける
ALTER TABLE calculation_item ADD COLUMN special_charge varchar(20) CHECK (special_charge IN ('一部保険外療養', '長期収載品'));

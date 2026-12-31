-- 自賠責の明細書の欄（BR-308）。自賠責の分だけが持つ
ALTER TABLE calculation_item ADD COLUMN statement_column varchar(10) CHECK (statement_column IN ('技術', '薬剤等', '診察', 'その他', '食事'));
ALTER TABLE calculation_item ADD COLUMN is_column_manual boolean;
ALTER TABLE calculation_item ADD CHECK (is_column_manual IS NOT TRUE OR statement_column IS NOT NULL);

-- 自賠責の、薬剤等の欄に入る 1 回の点数。points に含む（BR-322）
ALTER TABLE calculation_unit ADD COLUMN medicine_points integer NOT NULL DEFAULT 0;

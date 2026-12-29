-- 読み取ったバーコードから、ラベルを一つに決める（UC-048、UC-049）
CREATE UNIQUE INDEX ON barcode_label (code);

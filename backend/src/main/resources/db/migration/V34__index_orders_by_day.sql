-- 部門の依頼一覧（UC-051）。1 日分のオーダーを読む
CREATE INDEX ON orders (start_date, kind);

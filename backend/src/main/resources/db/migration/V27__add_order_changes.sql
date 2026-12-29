-- オーダーを編集したときの、前後の差分（UC-041 A2）
ALTER TABLE order_status_history ADD COLUMN changes text;

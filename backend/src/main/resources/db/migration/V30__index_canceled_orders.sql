-- 実施者がまだ確認していない取消（UC-047 A6）を、依頼一覧で読む
CREATE INDEX ON orders (status) WHERE status = '取消済';

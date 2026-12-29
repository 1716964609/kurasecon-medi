-- 取得した内容を、職員が差異を確認してから反映するまで残す（UC-017）
ALTER TABLE qualification_check ADD COLUMN content text;

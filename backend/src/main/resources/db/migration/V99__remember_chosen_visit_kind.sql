-- 職員が、初診か再診かを自分で選んだか（UC-058 BR-486）。前からある会計は、選んでいないものとする
ALTER TABLE session_accounting ADD COLUMN is_visit_kind_chosen boolean NOT NULL DEFAULT false;

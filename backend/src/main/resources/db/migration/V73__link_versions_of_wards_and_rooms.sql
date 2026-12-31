-- 病棟と病室は、内容を変えると新しい 1 件になる。名前を変えても同じ場所と分かるように、最初の版の番号を持つ（BR-277）。最初の版では空
ALTER TABLE ward ADD COLUMN first_version_id bigint REFERENCES ward (id);
CREATE INDEX ON ward (first_version_id);
ALTER TABLE room ADD COLUMN first_version_id bigint REFERENCES room (id);
CREATE INDEX ON room (first_version_id);

-- 前からある版は、これまでと同じ決まり（同じ名前なら同じ場所）でつなぐ
ALTER TABLE ward NO FORCE ROW LEVEL SECURITY;
ALTER TABLE room NO FORCE ROW LEVEL SECURITY;

UPDATE ward w SET first_version_id = f.first_id
FROM (SELECT id, first_value(id) OVER (PARTITION BY medical_institution_id, name ORDER BY valid_from NULLS FIRST, id) AS first_id FROM ward) f
WHERE w.id = f.id AND f.first_id <> w.id;

UPDATE room r SET first_version_id = f.first_id
FROM (SELECT room.id, first_value(room.id) OVER (PARTITION BY COALESCE(ward.first_version_id, ward.id), room.name ORDER BY room.valid_from NULLS FIRST, room.id) AS first_id
      FROM room JOIN ward ON ward.id = room.ward_id) f
WHERE r.id = f.id AND f.first_id <> r.id;

ALTER TABLE ward FORCE ROW LEVEL SECURITY;
ALTER TABLE room FORCE ROW LEVEL SECURITY;

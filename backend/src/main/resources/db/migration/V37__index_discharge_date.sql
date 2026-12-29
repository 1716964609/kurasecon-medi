-- 過去の日の病棟の状況で、その日より後に退院した患者を探す（UC-077、NFR-005）
CREATE INDEX ON hospitalization (discharged_on);

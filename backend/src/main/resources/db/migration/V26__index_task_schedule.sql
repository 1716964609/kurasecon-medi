-- 日ごとの予定の一覧（UC-037、UC-049）は、予定日で読む
CREATE INDEX ON task (scheduled_date);

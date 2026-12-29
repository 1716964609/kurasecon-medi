-- 音声から作った下書きの、聞き取ったバイタルサインと録音の保存場所（UC-032）
ALTER TABLE ai_draft ADD COLUMN vitals text;
ALTER TABLE ai_draft ADD COLUMN recording_keys text;

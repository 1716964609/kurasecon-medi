-- 診療行為を、名前、読み、区分番号、コードで探す（UC-039、UC-043、BR-513）

-- 名前と読みを、全角と半角、大文字と小文字、ひらがなとカタカナを区別しない形にしたもの
ALTER TABLE medical_procedure_master ADD COLUMN search_text text
    GENERATED ALWAYS AS (translate(lower(normalize(name || ' ' || coalesce(kana, ''), NFKC)), 'ぁあぃいぅうぇえぉおかがきぎくぐけげこごさざしじすずせぜそぞただちぢっつづてでとどなにぬねのはばぱひびぴふぶぷへべぺほぼぽまみむめもゃやゅゆょよらりるれろゎわゐゑをんゔゕゖ', 'ァアィイゥウェエォオカガキギクグケゲコゴサザシジスズセゼソゾタダチヂッツヅテデトドナニヌネノハバパヒビピフブプヘベペホボポマミムメモャヤュユョヨラリルレロヮワヰヱヲンヴヵヶ')) STORED;

CREATE INDEX medical_procedure_master_section_idx ON medical_procedure_master (section_code text_pattern_ops);
CREATE INDEX medical_procedure_master_code_idx ON medical_procedure_master (code text_pattern_ops);

-- 最近 3 か月に算定した回数を数える
CREATE INDEX calculation_history_date_idx ON calculation_history (calculated_on);

-- 算定ルールを、条件と根拠の文字で探す（UC-005、BR-546）

-- 全角と半角、大文字と小文字、ひらがなとカタカナを区別しない形にしたもの。診療行為の search_text と同じ形
ALTER TABLE calculation_rule ADD COLUMN search_text text
    GENERATED ALWAYS AS (translate(lower(normalize(coalesce(requirement, '') || ' ' || coalesce(source, ''), NFKC)), 'ぁあぃいぅうぇえぉおかがきぎくぐけげこごさざしじすずせぜそぞただちぢっつづてでとどなにぬねのはばぱひびぴふぶぷへべぺほぼぽまみむめもゃやゅゆょよらりるれろゎわゐゑをんゔゕゖ', 'ァアィイゥウェエォオカガキギクグケゲコゴサザシジスズセゼソゾタダチヂッツヅテデトドナニヌネノハバパヒビピフブプヘベペホボポマミムメモャヤュユョヨラリルレロヮワヰヱヲンヴヵヶ')) STORED;

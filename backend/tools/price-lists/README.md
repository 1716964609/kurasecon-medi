# 薬価と材料価格の一覧を読み取るプログラム

`src/demo/resources/price/` の CSV を、厚生労働省の一覧と告示から作る。Python の標準のライブラリだけを使う。出典は `src/demo/resources/price/SOURCES.md` に書く。

1. 薬価基準収載品目リストの Excel を一つのフォルダに、NDB オープンデータの処方薬の Excel を別のフォルダに置く
2. `python3 -I medicines.py <薬価のフォルダ> <処方薬のフォルダ> <選定療養の対象の Excel> ../../src/demo/resources/price`
3. 材料価格基準のページを `m1.html` からの名前で一つのフォルダに保存する
4. `python3 -I equipment.py <材料のフォルダ> <NDB の特定保険医療材料の Excel> ../../src/demo/resources/price`

| ファイル | 内容 |
|---|---|
| `medicines.py` | 薬、採用薬の見本、選定療養の対象 |
| `equipment.py` | 特定器材。別表Ⅰ～Ⅲだけを読む |
| `equipment-codes.tsv` | 名前だけでは決まらない器材のコード。「-」は、見本のコードにするもの |
| `workbook.py` | Excel の表を読む |

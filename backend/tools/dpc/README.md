# DPC 電子点数表を読み取るプログラム

`src/demo/resources/dpc/` の二つの CSV を作る。Python の標準のライブラリだけを使う。出典は `src/demo/resources/dpc/SOURCES.md` に書く。

`python3 -I build.py <電子点数表の xlsx> ../../src/demo/resources/price/medicines.csv.gz ../../src/demo/resources/dpc`

| ファイル | 内容 |
|---|---|
| `build.py` | すべてのシートを読み、分類と定義を 1 行ずつにする。最後に、変換テーブルの全行が一つの分類に決まることを確かめる |
| `groups.tsv` | 薬価の一覧の成分名と、そのままでは合わない薬。名前、成分名の形、薬価基準収載医薬品コードの先頭。コードの先頭に「=」を付けると、成分名を見ず、そのコードだけにする |
| `treatments.tsv` | 化学療法や放射線療法など、薬でないものの見分け方と、根拠 |

見分け方の書き方は、`docs/entity-model.md` の DPC_DEFINITION の `rule` にある。薬価の一覧にない薬、見分けられない記号、医師が確かめる条件は、終わりに一覧で表示する。

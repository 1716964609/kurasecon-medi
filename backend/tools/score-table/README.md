# 点数表を告示から読み取るプログラム

`src/demo/resources/score/items/`（部ごとの CSV）を、告示の文から作る。Python の標準のライブラリだけを使う。出典は `src/demo/resources/score/SOURCES.md` に書く。

## 動かし方

1. 「診療報酬の算定方法」（厚生労働省法令等データベース、`https://www.mhlw.go.jp/web/t_doc?dataId=84aa9729&dataType=0&pageNo=1` から 31 ページ）を `p1.html`～`p31.html` として保存する。間を空けて取得する
2. NDB オープンデータの医科診療行為の zip から、コードの一覧を作る：`python3 -I ndb.py <zip> ndb.json`
3. `python3 -I build.py <ページのフォルダ> ndb.json ../../src/demo/resources/score/items [手元のマスター]`

最後の引数は、国の診療行為マスター（`backend/local-masters/` に置いたもの）。渡すと、点数と番号が合わないコードを外す。マスターの行は書き出さない。

## ファイル

| ファイル | 内容 |
|---|---|
| `notice.py` | ページから、区分、項目、注の木を作る |
| `table.py` | 木から、1 項目 1 行の表を作る。注の加算と減算も行にする |
| `hand.tsv` | 機械で読み切れない注と通則を、目で読んで書いた行。`{o}` は区分の名前に、`{2イ}` はその項目の名前に置き換わる |
| `codes.py` | NDB のコードを、名前の近さと点数で一対一に対応させる。目で見て違うと分かったものは `REFUSED` に書く |
| `codes.tsv` | 一度決めたコード。次に作るときも変えない。9 で始まるものは見本のコード |
| `columns.py` | 注の文から、計算と検査に使う列（入院と外来、病院と診療所、年齢、外来管理加算、判断料、まとめの検査、届出）を決める |
| `columns-hand.tsv` | 機械で読み切れない列の値と、その根拠 |
| `kana.swift`、`kana-fix.tsv` | 名前の読みを作る（macOS だけ）と、読み違えの直し |
| `fixed.csv` | 依頼 14 で作った 159 項目。名前、コード、きざみ値をそのまま使う |
| `choices.py` | 同じ区分の中の項目を、面積や部位などの値で選ぶための条件（`choice` 列）を、名前から作る |
| `counts.py` | NDB オープンデータから、項目のコードと 1 年の算定回数だけを取り出す：`python3 -I counts.py <zip> ../../src/demo/resources/score/counts.csv.gz` |
| `coverage.py`、`coverage.tsv` | 全項目の種類と状態、自動で算定できる割合を数えて、`docs/calculation-coverage.md` と `.csv` を書き出す：`python3 -I coverage.py ../../src/demo/resources/score ../../src/demo/resources/score/counts.csv.gz ../../../docs/calculation-coverage.csv ../../../docs/calculation-coverage.md`。機械で決まらない状態と理由は `coverage.tsv` に書く |
| `scope.py` | DPC の点数に含まれる項目か（保医発0318第4号 第3の1(3)）を、区分番号と注の番号から決める。直接動かすと、手元のマスターと合った件数を表示する：`python3 -I scope.py ../../src/demo/resources/score/items <手元のマスター>` |
| `build.py` | 上をまとめて、部ごとの CSV を書き出す |

## 一緒に取れない項目、含まれる項目、回数

`src/demo/resources/score/relations/`（部ごとの CSV）は、告示の注と通知の文から作る。

`python3 -I relations.py <ページのフォルダ> <通知の文字> ../../src/demo/resources/score/items ../../src/demo/resources/score/relations`

通知の文字は、留意事項の通知の別添 1（PDF）から取り出した文。

| ファイル | 内容 |
|---|---|
| `rules.py` | 注と通知の文から、「算定しない」「含まれる」「月 1 回に限り」などを読む |
| `circular.py` | 通知の文を、区分ごとに分ける |
| `rules-hand.tsv` | 機械で読み切れない決まりを、目で読んで書いたもの |
| `rules-drop.tsv` | 機械が読み違えたものと、その理由 |
| `relations.py` | 上をまとめて、部ごとの CSV を書き出す |

電子点数表とは、手元で突き合わせただけで、行は写していない。

## 入院料と加算

`python3 -I wards.py <ページのフォルダ> ../../src/demo/resources/score/items ../../src/demo/resources/score/wards.csv ../../src/demo/resources/score/rules-wards.csv`

`wards.py` は、入院料の注から、入院料ごとに算定できる加算の表と、入院料を決めるルールを書き出す。読めない加算の名前があれば、止まって名前を表示する。

## 加算のルールと、その例

`support.py` は、第 15 部のルールを、区分の番号と名前から組み立てる：`python3 -I support.py ../../src/demo/resources/score/items ../../src/demo/resources/score/rules-support.csv`

`examples.py` は、加算のルールごとに、条件に合う例と合わない例を作る：`python3 -I examples.py ../../src/demo/resources/score ../../src/test/resources/score/additions.tsv`。ルールを足したら作り直す。答えは計算のプログラムとは別に求めるので、`Uc058AdditionRulesTest` で食い違いが分かる。

## 読み取れない注

次の注は、点数を上げ下げするのではなく、複数の項目の合計の上限や、ほかの項目の点数の読み替えを定めているので、行にしない。`build.py` が番号を表示する。

## 手元の国のマスターで見本を作る

`backend/local-masters/`（git の対象外）に、診療報酬情報提供サービスの診療行為マスター（`s_日付.csv`）と、医科電子点数表の CSV（`tensuhyo/`）をもとの形のまま置く。環境変数 `KURASECON_LOCAL_MASTERS` にフォルダの場所を渡して `./gradlew loadDemoData` を動かすと、全件で見本を作る。渡さなければ、リポジトリにある、告示から作った点数表を使う。ファイルの行は、リポジトリ、ログ、文書に入れない。

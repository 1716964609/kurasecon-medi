# 暮らせこん・メディ

病院向け電子カルテ・オーダー・レセコンの個人 POC。AI Unified Process（AIUP）で進める。

## 仕様

- 正は `docs/`。vision、requirements、entity-model、use-cases、traceability がある。
- 自賠責（交通事故の診療費、UC-078～089、BR-301～368）は、`docs/kurasecon-medi-jibaiseki-v1.0.md` を正とする。UC の状態も、この文書の中で変える。
- 算定ナビ（診察と病棟に出す算定の手がかり、UC-090～095、BR-401～433）は、`docs/kurasecon-medi-santei-navi-v1.0.md` を正とする。UC の状態も、この文書の中で変える。
- 外国人患者の受入れ（氏名と言語、海外の薬、説明の記録、費用の見込み、UC-099～104、BR-454～484）は、`docs/kurasecon-medi-gaikokujin-v1.0.md` を正とする。UC の状態も、この文書の中で変える。
- サーバーで動かすこと（AWS、リリース、バックアップ、計測）は、`docs/kurasecon-medi-infrastructure-plan-v1.0.md` を正とする。
- 実装はユースケース（UC）単位で行う。着手前に、その UC と、対応する要求、使うエンティティを読む。
- 仕様にないことは推測で実装せず、質問する。
- 仕様を変えるときは、先に `docs/` を直して承認を得てから、コードを直す。
- 仕様、コード、テストは同じコミットに入れる。

## 構成

- `backend/`：Kotlin、Ktor、Koin、Exposed、PostgreSQL 18
- パッケージは `com.sunlightjetrans.kurasecon.medi`。その下を `karte`、`order`、`billing`（レセコン）に分ける。
- 表の作成と変更は Flyway で行う。`backend/src/main/resources/db/migration/` に新しい番号の SQL を追加し、実行済みのファイルは変えない。
- リリースした後のマイグレーションは、足すだけにする。前の版のアプリが、新しい表のままで動くこと。列や表の削除、名前の変更、必須への変更は、使わなくなった次のリリースで行う。
- 共通部分は `backend/src/main/kotlin/common/` にある。使い方は次のとおり。
  - 表は `XxxTables.kt` にあり、`RecordTable` の `add`、`save`、`get`、`lock`、`list` で読み書きする。
  - 操作は `UcNNN...kt` に `Query` または `Mutation` として書き、各モジュールの Koin のモジュールに登録する。ログインは既定で必須で、不要な操作にだけ `@PublicOperation` を付ける。
  - 1 リクエストが一つのトランザクションになり、医療機関は自動で設定される。`actor()` が操作した職員、`AppClock` が現在の日時を返す。
  - 操作や型を変えたら、`./gradlew exportGraphqlSchema` で `backend/schema.graphql` を書き出し、同じコミットに入れる。古いままだと `build` が失敗する。
  - 業務上の理由で断るときは `reject` または `validate` を使い、BR の番号を渡す。
  - 前のモジュールから後ろのモジュールへは `enqueue` で知らせ、`JobHandlers` に受け取る処理を登録する。
  - テストは `KuraseconTest` を継承する。`clinic()` で架空の医療機関を作り、`at()` で時計を合わせる。データベースは `kurasecon_medi_test` を使い、テストごとに空にする。
- `backend/src/demo/` は、画面を試すための架空のデータ（`./gradlew loadDemoData`）。サーバーには入らない。
- 依存は billing → order → karte の一方向だけ。逆方向は PostgreSQL のキューで通知する（C-002）。

## 守ること

- 金額と点数に Double と Float を使わない。Kotlin は BigDecimal、PostgreSQL は numeric（NFR-025）。
- 端数処理は、ルールで定められた段階でだけ行う（NFR-025）。
- マスターは有効期間ごとに保存し、上書きしない（NFR-035）。
- オーダーの種類は sealed 型で表す（NFR-041）。
- 医療機関ごとのデータを持つ表には RLS を付け、FORCE ROW LEVEL SECURITY も指定する（NFR-011）。
- 患者データはすべて架空のものを使う（C-004）。ログに患者氏名を出さない（NFR-022）。
- 外部システムには接続せず、アプリ内のシミュレーターを使う（C-003）。
- 増え続ける表と大きなマスターを全件読まない。一覧の中で 1 件ずつ読まない（N+1）。詳しくは `docs/implementation-guide.md` の第 2 節（NFR-005）。
- 利用者に返すエラーの文は「です・ます」で書く。
- パスワードと API キーをコミットしない。このリポジトリは公開である。

## テスト

- テスト名に UC または BR の番号を付ける（NFR-044）。
- 内部構造ではなく、業務の言葉で書く（NFR-043）。
- 実装後は `backend/` で `./gradlew build` を通す。PostgreSQL の起動が必要。
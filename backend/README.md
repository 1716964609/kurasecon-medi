# backend

This project was created using the [Ktor Project Generator](https://start.ktor.io).

Here are some useful links to get you started:
 * [Ktor Documentation](https://ktor.io/docs/home.html)
 * [Ktor GitHub page](https://github.com/ktorio/ktor)
 * [Ktor Slack chat](https://app.slack.com/client/T09229ZC6/C0A974TJ9). [Request an invite](https://surveys.jetbrains.com/s3/kotlin-slack-sign-up).


## Features
Here's a list of features included in this project:

| Name | Description |
|------|-------------|

## Building & Running
To build or run the project, use one of the following tasks:


| Task | Description |
|------|-------------|
| `./gradlew test`    | Run the tests     |
| `./gradlew test -PtestShard=1/4` | テストを四つの組に分け、1 番目だけを動かす。組はクラスの名前から決まる。`build` にも付けられ、`schema.graphql` の検査は 1 番目の組だけが行う |
| `./gradlew build`   | Build the project |
| `./gradlew run`     | Run the server    |
| `./gradlew exportGraphqlSchema` | GraphQL のスキーマを `schema.graphql` に書き出す。スキーマを変えたら実行し、一緒にコミットする（古いと `build` が失敗する） |
| `./gradlew loadDemoData` | 画面を試すための架空のデータを入れる（下を見る） |

### 画面を試すための架空のデータ

サーバーを止めてから、職員のパスワード（8 文字以上で、英大文字、英小文字、数字、記号を含む）を環境変数で渡して実行する。値が履歴に残らないように、`read` で入力する。

```
read -rs KURASECON_DEMO_PASSWORD && export KURASECON_DEMO_PASSWORD
./gradlew loadDemoData
```

- 架空の医療機関を二つ、職員、病棟と病室、マスター、患者、受付、入院、オーダーを、データベース `kurasecon_medi` に登録する。すでに医療機関があれば、何もしない。
- 架空みなと病院の「架空 再来」には、1 か月前と 2 か月前の外来（診療録と処方つき）がある。今日の受付はない。
- 検体検査の検査コードは、架空の白血球数が `K001`、架空の炎症反応が `K002`。検査会社の CSV（見出しは「オーダー番号,検査コード,値,コメント」）の取り込みを試せる。取り込めるのは、受諾したオーダーだけである。
- 支払方法、保険外診療、施設基準と条件、セットとフォルダ、記録のテンプレート、看護問題、ファイルのフォルダ、検査項目のグループもある。名称、金額、基準値は架空のもので、医療機関番号（`1319910001`、`1319910002`）は、請求ファイルを作れる 10 桁の形にしてある。
- 職員のメールアドレスと、ワンタイムパスワードの鍵を表示する。鍵は認証アプリに登録する。パスワードと鍵はコミットしない。
- `doctor1@minato.example` は二つの医療機関に所属するので、ログインの後に医療機関を選べる。

If the server starts successfully, you'll see the following output:
```
2024-12-04 14:32:45.584 [main] INFO  Application - Application started in 0.303 seconds.
2024-12-04 14:32:45.682 [main] INFO  Application - Responding at http://0.0.0.0:8080
```

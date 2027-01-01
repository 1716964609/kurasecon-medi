# フロントエンドと BFF

Next.js で作る。画面と BFF を同じ Node.js の上で動かす（`docs/requirements.md` の C-001）。

## 起動

```bash
npm install
npm run dev
```

http://localhost:3000 を開く。何も設定しないと、見本のデータだけで動く。

バックエンドにつなぐときは、`backend/` を起動してから、`.env.local` に場所を書く。

```
BACKEND_URL=http://localhost:8080
```

空のデータベースには、`backend/README.md` のとおりに架空のデータを入れておく。

### 入力しないでログインする

ログインの画面に「パスワードなしで試す」を出すと、職種の一覧から選ぶだけでログインできる。サーバーが、準備した職員のパスワードとワンタイムパスワードを使って、ふつうのログインと同じ確認を受ける。バックエンドの確認は省かない。

```bash
read -rs KURASECON_DEMO_PASSWORD && export KURASECON_DEMO_PASSWORD   # loadDemoData で使ったパスワード
npm run demo:staff
echo 'DEMO_STAFF_FILE=../backend/local-data/demo-staff.json' >> .env.local
```

- `demo-staff.json` には、パスワードと鍵が入る。サーバーだけが読み、画面には職種の名前だけを渡す。`backend/local-data/` は Git に入らない。
- `DEMO_STAFF_FILE` がなければ、このボタンは出ない。架空のデータのほかでは、設定しない。
- データベースを作り直したら、`npm run demo:staff` をもう一度実行する。

つなぐと、S01～S44 と S47 のすべての画面がバックエンドのデータで動く。画面の一覧は [docs/screens.md](../docs/screens.md) にある。

### 手引きの AI に聞く

手引きの「AI に聞く」は、何も設定しないと、手引きの検索で答える。ChatGPT API を使うときは、`.env.local` に鍵とモデルを書く。

```
GUIDE_AI_API_KEY=（鍵）
GUIDE_AI_MODEL=（Structured Outputs に対応したモデル）
```

- バックエンドにつないでいるときは、一人 1 日 5 回、全体で 1 日 50 回まで AI に聞く。数えるのはバックエンドで、使い切ると検索で答える。
- 送るのは、質問と手引きの本文だけにする。患者の情報と医療の判断を聞く質問は、送る前に断る（`src/guide/ask.ts`）。
- 質問と答えは、保存もログへの出力もしない。

画面の名前やボタンを変えたら、手引きと食い違っていないかを調べる。

```bash
npm run check:guide
```

## 型

画面で使う GraphQL の操作の型は、`backend/schema.graphql` から作る。操作を足すか、スキーマが変わったら実行し、`src/gql/` も一緒にコミットする。

```bash
npm run codegen
```

操作は `graphql(` で囲んで書き、読むときは `useData`（続きのある一覧は `usePages`）、書き込むときは `useAction` に渡す（`src/lib/query.ts`）。書き込みが終わると、開いている画面を読み直す。

オーダーは 9 種類ある。種類ごとの違いは `src/features/orders/order-forms.tsx` の表だけに書き、処方だけは専用の画面にする。

## 構成

| 場所                                 | 中身                                                                                          |
| ------------------------------------ | --------------------------------------------------------------------------------------------- |
| `src/app/`                           | URL ごとのページ。`src/app/api/` は BFF の入口                                                |
| `src/bff/`                           | BFF。バックエンドの呼び出しと、ログイン中の人の情報。サーバーだけで動く                       |
| `src/lib/api.ts`、`src/lib/query.ts` | 画面から BFF を呼ぶ関数                                                                       |
| `src/gql/`                           | `npm run codegen` が作る型。手で直さない                                                      |
| `src/proxy.ts`                       | ログインの状態に合う画面へ送る                                                                |
| `src/features/`                      | 画面                                                                                          |
| `src/guide/`                         | 使い方の説明。ヘルプセンター（`/help`）と、画面の中の手引きの両方で使う                       |
| `src/components/`                    | 画面で共通に使う部品                                                                          |
| `src/fake/`                          | 見本のデータと、見本の画面。交通事故の計算は `accident-costs.ts`、画面は `screens/accidents/` |

## BFF の決まり

- 画面からバックエンドに直接つながない。GraphQL は `/api/graphql`、ログインは `/api/session`、ファイルは `/api/files` を通す。
- BFF は操作をそのまま渡し、ログイン中の人の情報を付けるだけにする。業務の判断と検査は、バックエンドで行う。
- ログインのトークンは HttpOnly の cookie に置き、画面の JavaScript に渡さない。
- アクセストークンは 1 時間で切れる。切れていたら BFF が更新し、もう一度だけ呼ぶ。更新用のトークンも切れたら（ログインから 12 時間）、ログインに戻す。
- 患者の情報を端末に残さない。応答には `Cache-Control: no-store` を付け、ログアウトと医療機関の切り替えではページを読み直す（NFR-021）。
- ほかのサイトのページから送られた操作は断る。
- ログに、送った内容と返ってきた内容を出さない（NFR-022）。

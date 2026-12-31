# 暮らせこん・メディ

中小病院向けの電子カルテ、オーダー、レセコンを一つにした Web システム。

株式会社ヘンリーのクラウドネイティブな電子カルテ「Henry」を手本に、公開資料と診療報酬のルールを調べ、仕様からバックエンド、画面までを個人で作った。医師の指示が、そのまま各部門の仕事になり、会計と請求の根拠になるところまでつながっている。

**https://kurasecon-medi.sunlightjetrans.com** で動いている。ログインの画面の「パスワードなしで試す」から職種を選ぶと、登録もパスワードもなしで、その職種の画面を使える。自由に書き換えてよく、見本のデータは毎朝 5 時に、その日の日付で作り直す。日本からだけ開ける。

> **個人のプロジェクトで、株式会社ヘンリーの公式のものではない。** 見本の患者、医療機関、薬、点数、薬価は架空で、実際の診療と請求には使えない。オンライン資格確認などの外部のシステムには接続せず、アプリの中のシミュレーターで代える。

## 画面

| | |
|---|---|
| ![診察の画面](docs/images/consultation.webp) **診察**：左に過去の記録、右に今日の診療録。オーダーと病名も同じ画面で出す | ![患者のカレンダー](docs/images/patient-calendar.webp) **患者のカレンダー**：バイタル、注射の実施、検査、食事を、日付の並びで見る |
| ![病棟の病床マップ](docs/images/wards.webp) **病棟**：病床の空き、入退院の予定、転棟を管理する | ![外来会計](docs/images/outpatient-billing.webp) **外来会計**：オーダーから自動で算定し、診療録と並べて確かめる |
| ![コストカレンダー](docs/images/cost-calendar.webp) **コストカレンダー**：入院の費用を日ごとに取り込み、請求の前に問題を知らせる | ![自賠責の明細書](docs/images/accident-statement.webp) **自賠責の明細書**：交通事故の診療費を保険会社に請求し、入金まで追う |
| ![算定ナビ](docs/images/billing-hints.webp) **算定ナビ**：診察の途中で、足りない記録と算定できそうな項目を知らせる | ![ヘルプセンター](docs/images/help-center.webp) **ヘルプセンター**：職種ごとの手引き。ログインしなくても読める |

画面は 46 ある。一覧と移動の流れは [docs/screens.md](docs/screens.md) にある。

## できること

| 領域 | 内容 |
|---|---|
| 電子カルテ | 受付、オンライン資格確認、外来と入院の診療録、代行入力の承認、傷病名、バイタルと評価、看護計画、入退院と病床 |
| オーダー | 処方、注射、検体検査、生体検査、照射、リハビリ、食事、会計依頼、輸血の 9 種類。電子処方箋、バーコードの三点認証、検査結果の取り込み |
| レセコン | 外来と入院の算定、DPC、公費と高額療養費、特別の料金、請求と領収、レセプトの点検、UKE ファイル、返戻と再請求、労災、自賠責 |
| 算定ナビ | 算定に必要な記録の不足、算定漏れ、請求できないおそれを、診察と病棟の画面に出す。医療事務から医師への確認、返戻と減点からの自院の手がかり |
| 管理 | 国のマスターと算定ルールの版、院内マスター、施設基準と様式 9、権限と二要素認証 |
| 手引き | 説明 88 件と、9 職種の手引き。どの画面でも、横に開いて読みながら操作できる |

ユースケースは 95 ある。90 は実装とテストが終わり、5 は一部を残している（[まだないもの](#まだないもの)）。バックエンドのテストは 1,285 件ある。

## 構成

```mermaid
flowchart LR
    B["ブラウザ<br>React"] --> N["Next.js<br>画面と BFF"]
    N -->|GraphQL| K
    subgraph K["Kotlin / Ktor（モジュラーモノリス）"]
        direction LR
        R["billing<br>レセコン"] --> O["order<br>オーダー"] --> C["karte<br>電子カルテ"]
    end
    K --> P[("PostgreSQL<br>データとキュー")]
    K -.-> S["シミュレーター<br>資格確認、電子処方箋、<br>精算機、オンライン請求"]
```

| 層 | 技術 |
|---|---|
| フロントエンドと BFF | TypeScript、React 19、Next.js 16、TanStack Query、Tailwind CSS 4 |
| バックエンド | Kotlin、Ktor、Koin、Exposed、graphql-kotlin |
| データベース | PostgreSQL 18、Flyway |
| インフラ | AWS（CloudFront、EC2、S3、Systems Manager）、Terraform、GitHub Actions |

### 設計で大事にしたこと

- **依存は一方向だけにする。** レセコンはオーダーとカルテを使い、逆は使わない。逆向きの知らせは、業務のデータと同じトランザクションで PostgreSQL のキューに書く。業務が取り消されれば、知らせも消える。
- **過去を変えない。** 点数、薬価、算定ルールは有効期間ごとに保存し、過去の診療は当時のルールで計算する。改定の前後で、二つの版が同時に使える。
- **1 円も違わせない。** 金額と点数に浮動小数点数を使わず、端数は決められた段階でだけ処理する。一部保険外療養、長期収載品、高額療養費、自賠責は、公開された計算例を自動テストにしている。
- **医療機関のデータを二重に分ける。** バックエンドの検査に加え、PostgreSQL の行レベルセキュリティでも、ほかの医療機関の行を見えなくする。
- **つなぎ忘れをコンパイルで見つける。** オーダーの種類を sealed 型で表し、種類を足したのに会計につないでいない箇所があると、コンパイルが通らない。
- **患者の情報を残さない。** ブラウザに保存せず、ログに氏名を出さない。

## 公開とリリース

```mermaid
flowchart LR
    U["利用者"] --> CF["CloudFront"] --> NG["Nginx"]
    subgraph EC["EC2 1 台（メモリ 2 GB、IPv6 だけ）"]
        direction LR
        NG --> W["Next.js"] --> A["Ktor"] --> D[("PostgreSQL")]
    end
    GH["GitHub Actions<br>検査とビルド"] -->|リリース物| S3[("S3")]
    GH -->|SHA だけを渡す| SSM["Systems Manager"] --> EC
    S3 --> EC
```

main に入れると、すべてのテスト、型、手引きと画面の食い違い、秘密の値の混入を調べ、通ったものだけを自動でリリースする。

- **動かなければ、自動で前の版に戻す。** 切り替えの前にデータベースを書き出し、新しい版の準備ができたことを 3 回続けて確かめてから、入口を開ける。確かめられなければ、プログラムも、変わったデータベースも元に戻す。
- **長く使う鍵を置かない。** GitHub から AWS へは OIDC で一時的な権限だけを受け取り、できるのはリリース物を置くことと、決まった手順を動かすことだけにする。サーバーに SSH の入口はない。
- **2 GB に収める。** JVM と Node.js 自身の上限を先に効かせ、systemd の上限は最後の柵にする。

サーバーが壊れても、Terraform とスクリプトで作り直せる。手順は [infra/README.md](infra/README.md)、理由は [インフラ計画](docs/kurasecon-medi-infrastructure-plan-v1.0.md) にある。

## 動かす

### 画面だけを見る

Node.js 20.9 以上があれば、見本のデータで動く。データベースもバックエンドもいらない。

```bash
cd frontend
npm install
npm run dev
```

http://localhost:3000 を開く。

### バックエンドにつなぐ

PostgreSQL 18 と JDK 21 を使う。まず、空のデータベースを作る。

```bash
createuser kurasecon_medi
createdb -O kurasecon_medi kurasecon_medi
```

次に、架空のデータを入れて、サーバーを起動する。パスワードは 8 文字以上で、英大文字、英小文字、数字、記号を含める。

```bash
cd backend
read -rs KURASECON_DEMO_PASSWORD && export KURASECON_DEMO_PASSWORD
./gradlew loadDemoData
./gradlew run
```

`loadDemoData` は、職員のメールアドレスと、ワンタイムパスワードの鍵を表示する。鍵を認証アプリに登録しておく。

最後に、`frontend/.env.local` にバックエンドの場所を書き、`npm run dev` で開く。

```
BACKEND_URL=http://localhost:8080
```

サーバーのように Gradle のない場所では、`./gradlew demoDistribution` で `backend/build/distributions/release/` に出したものだけで動く。設定は、`KURASECON_PORT` や `KURASECON_DATABASE_URL` などの環境変数で変えられる（名前と初期値は `backend/src/main/resources/application.yaml`）。

```bash
java -cp "backend.jar:demo/*" com.sunlightjetrans.kurasecon.medi.demo.MainKt
java -jar backend.jar
```

`KURASECON_DEMO_QUIET=true` にすると、見本のデータを入れたときに、メールアドレスも鍵も出さず、件数だけを出す。

録音と薬の写真を、手元で本物の AI（ChatGPT API）に読ませて試すときだけ、次の四つを渡してサーバーを起動する。渡さなければ、アプリの中の代わりの実装で動き、外には何も送らない。入れてよいのは、架空の録音と写真だけである。公開するサーバーには、鍵を置かない。

| 環境変数 | 内容 |
|---|---|
| `KURASECON_AI_API_KEY` | API の鍵 |
| `KURASECON_AI_TRANSCRIPTION_MODEL` | 文字起こしのモデル |
| `KURASECON_AI_MODEL` | 文章と写真のモデル |
| `KURASECON_AI_DAILY_LIMIT` | 1 日の呼び出しの上限。サーバー全体で数え、再起動すると 0 に戻る |

テストは、`kurasecon_medi_test` という空のデータベースを同じように作り、`backend/` で `./gradlew test` を実行する。

## 文書

| 文書 | 内容 |
|---|---|
| [ビジョン](docs/vision.md) | だれの、どんな問題を解くのか。参考にした資料 |
| [要求カタログ](docs/requirements.md) | 機能要求、非機能要求、制約 |
| [ユースケース](docs/use-cases/README.md) | UC-001～077 の手順と業務ルール |
| [自賠責 補足文書](docs/kurasecon-medi-jibaiseki-v1.0.md) | 交通事故の診療費（UC-078～089）。要求からエンティティまで |
| [算定ナビ 補足文書](docs/kurasecon-medi-santei-navi-v1.0.md) | 診察と病棟に出す算定の手がかり（UC-090～095）。ビジョンからエンティティまで |
| [外国人患者の受入れ 補足文書](docs/kurasecon-medi-gaikokujin-v1.0.md) | 氏名と言語、海外の薬、説明の記録、費用の見込み（UC-099～104）。ビジョンからエンティティまで |
| [インフラ計画](docs/kurasecon-medi-infrastructure-plan-v1.0.md) | AWS での公開、リリース、バックアップ、計測 |
| [エンティティモデル](docs/entity-model.md) | 表と列、関係 |
| [画面](docs/screens.md)、[画面の決まり](docs/ui-guidelines.md) | 画面の一覧と移動、見た目と言葉の決まり |
| [トレーサビリティ表](docs/traceability.md) | 要求、ユースケース、エンティティの対応 |
| [仕様の未解決事項](docs/open-questions.md) | 実装の途中で見つけた、仕様に足りないことと、その扱い |

## 作り方

仕様駆動開発（SDD）で進めた。

1. 要求、ユースケース、業務ルール、エンティティを、先に文書に書く。この文書を正とする。
2. ユースケースを一つずつ実装し、仕様、コード、テストを同じコミットに入れる。テストの名前には、ユースケースか業務ルールの番号を付ける。
3. 途中で仕様の不足を見つけたら、[仕様の未解決事項](docs/open-questions.md)に残し、文書を直してからコードを直す。

## まだないもの

- **外部のシステムとの接続**：オンライン資格確認、電子処方箋、精算機、オンライン請求、音声の文字起こしと下書きは、シミュレーターである。
- **一部を残したユースケース**：国の公式ファイルの直接の読み込み（UC-004）、記録だけでは決まらない看護必要度と施設基準の判定（UC-054、UC-055）、DPC のレセプトのファイル（UC-069）、労災の長期給付とアフターケアの請求ファイル（UC-072）。
- **診療録の共同編集**：書いた内容を自動で保存するだけで、同時に編集するエディターはない。
- **手術のオーダーと予定**：手術の記録は書けるが、申し込みと予定の管理はない。

## ライセンス

[MIT License](LICENSE)

# インフラ

暮らせこん・メディを AWS で動かすためのもの。構成と理由は [インフラ計画](../docs/kurasecon-medi-infrastructure-plan-v1.0.md) にある。

| フォルダ | 内容 | 動かす場所 |
|---|---|---|
| `terraform/base` | ネットワーク、サーバー、データ用のディスク、バックアップ、リリース物の置き場所。暮らせこんのほかのソフトも使う | Mac |
| `terraform/medi` | CloudFront、証明書、DNS、GitHub の権限。メディだけのもの | Mac |
| `server` | サーバーの準備。OS のパッケージ、PostgreSQL、Nginx、systemd | Mac から送り、サーバーで動く |
| `deploy` | リリースと自動ロールバック | GitHub Actions とサーバー |

## 初めて作る

AWS CLI（ログイン済み）、Terraform 1.16 以上、GitHub CLI（ログイン済み）を使う。

```bash
# 1. 共通の土台
infra/terraform/init.sh base
terraform -chdir=infra/terraform/base apply

# 2. メディの入口と、リリースの権限
infra/terraform/init.sh medi
terraform -chdir=infra/terraform/medi apply

# 3. サーバーの準備。何度実行してもよい
infra/server/publish.sh

# 4. GitHub とつなぐ
infra/deploy/connect-github.sh
```

2 の前に、`infra/terraform/medi/terraform.tfvars` を作る。このファイルは Git に入らない。

```hcl
domain            = "example.com"
github_repository = "所有者@所有者の番号/名前@リポジトリの番号"
```

二つの番号は、`gh api repos/{owner}/{repo} --jq '"\(.owner.login)@\(.owner.id)/\(.name)@\(.id)"'` で、そのままの形で出る。

ここまで終わったら、GitHub の Actions で「リリース」を動かす。最初の版が動いたら、見本のデータを入れる。

```bash
infra/server/reset-demo.sh
```

## ふだんのこと

| したいこと | 方法 |
|---|---|
| リリースする | main に入れる。文書だけの変更では動かない |
| 前の版に戻す | Actions の「リリース」を、戻したい版の SHA を入れて動かす |
| 見本のデータを元に戻す | 毎朝 5 時に自動で行う。すぐ戻すときは `infra/server/reset-demo.sh` |
| サーバーの設定を変える | `server/` か `deploy/` を直し、`infra/server/publish.sh` |
| 本物の AI を使う、鍵を替える | `infra/server/set-ai-key.sh`。1 分ほど、画面が使えなくなる |
| 本物の AI をやめる | `infra/server/set-ai-key.sh --remove`。代わりの実装に戻る |
| サーバーに入る | `aws ssm start-session --target <サーバーの番号>` |
| ログを見る | サーバーで `journalctl -u kurasecon-medi-api -f` |
| 切り替えの状態を見る | サーバーで `sudo cat /var/lib/kurasecon/medi/state.json` |

## リリースの結果

| 終了コード | 意味 | 次にすること |
|---|---|---|
| 0 | 新しい版が動いている | なし |
| 10 | 切り替える前に止めた。前の版のまま | ログを見て、直してから、もう一度リリースする |
| 20 | 新しい版が動かず、前の版に戻した。データベースも戻した | 同上 |
| 22 | 自動では戻せなかったか、結果が分からない | サーバーに入って確かめる。S3 の `medi/lock.json` が残り、次のリリースは始まらない |

22 のときは、サーバーで状態を直してから、`medi/lock.json` を消す。

## サーバーを作り直す（NFR-003）

データ用のディスクと IPv6 は、サーバーとは別に持っている。サーバーだけを作り直しても、データは残り、DNS も変わらない。

```bash
terraform -chdir=infra/terraform/base apply -replace=aws_instance.app
infra/server/publish.sh
terraform -chdir=infra/terraform/medi apply
infra/deploy/connect-github.sh
```

最後に、Actions の「リリース」を、動いていた版の SHA を入れて動かす。

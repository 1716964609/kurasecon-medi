#!/bin/bash
# サーバーを、何もない状態から、リリースを受け取れる状態にする。何度実行しても同じ結果になる。
# Mac の publish.sh から SSM で呼ばれる。サーバーを作り直したとき（NFR-003）も、これだけで済む。
set -euo pipefail
umask 022

here="$(cd "$(dirname "$0")" && pwd)"
export AWS_DEFAULT_REGION=ap-northeast-1
# IPv6 だけのサーバーから使える入口
export AWS_USE_DUALSTACK_ENDPOINT=true

say() { echo "== $*"; }
parameter() { aws ssm get-parameter --with-decryption --name "/kurasecon/$1" --query Parameter.Value --output text; }

say "パッケージ"
dnf install -y -q postgresql18-server postgresql18-contrib java-21-amazon-corretto-headless nodejs24 nginx certbot xfsprogs

say "スワップ"
if [ ! -e /swapfile ]; then
  dd if=/dev/zero of=/swapfile bs=1M count=1024 status=none
  chmod 600 /swapfile
  mkswap /swapfile > /dev/null
fi
grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap defaults 0 0' >> /etc/fstab
grep -q '^/swapfile ' /proc/swaps || swapon /swapfile
echo 'vm.swappiness = 10' > /etc/sysctl.d/90-kurasecon.conf
sysctl -q -p /etc/sysctl.d/90-kurasecon.conf

say "データ用のディスク"
device="/dev/disk/by-id/nvme-Amazon_Elastic_Block_Store_${KURASECON_DATA_VOLUME/-/}"
[ -b "$device" ] || { echo "データ用のディスクが付いていません" >&2; exit 1; }
# 何も入っていないときだけ初期化する。前のサーバーから付け替えたものは、そのまま使う
if [ -z "$(wipefs --noheadings "$device")" ]; then
  mkfs.xfs -q -L kurasecon "$device"
  udevadm settle
fi
uuid="$(blkid -s UUID -o value "$device")"
[ "$(blkid -s LABEL -o value "$device")" = kurasecon ] || { echo "知らないディスクです" >&2; exit 1; }
mkdir -p /data
grep -q ' /data ' /etc/fstab || echo "UUID=$uuid /data xfs defaults,noatime,nofail 0 2" >> /etc/fstab
systemctl daemon-reload
mountpoint -q /data || mount /data

say "利用者と置き場所"
id kurasecon-medi > /dev/null 2>&1 || useradd --system --no-create-home --shell /sbin/nologin kurasecon-medi
install -d -m 755 /opt/kurasecon /opt/kurasecon/medi /opt/kurasecon/medi/releases /opt/kurasecon/pages /etc/kurasecon /data/kurasecon /data/kurasecon/medi
install -d -m 700 /var/lib/kurasecon /var/lib/kurasecon/medi
# サーバーを作り直すと利用者の番号が変わることがあるので、持ち主を付け直す
[ -d /data/kurasecon/medi/app ] || install -d -m 700 /data/kurasecon/medi/app
chown -R kurasecon-medi:kurasecon-medi /data/kurasecon/medi/app
echo 'd /run/kurasecon 0755 root root' > /etc/tmpfiles.d/kurasecon.conf
systemd-tmpfiles --create /etc/tmpfiles.d/kurasecon.conf
printf '{"bucket": "%s", "data_uuid": "%s"}\n' "$KURASECON_BUCKET" "$uuid" > /etc/kurasecon/server.json

say "リリースのスクリプト"
rm -rf /opt/kurasecon/deploy.new
cp -R "$here/../deploy" /opt/kurasecon/deploy.new
rm -rf /opt/kurasecon/deploy.old
[ ! -d /opt/kurasecon/deploy ] || mv /opt/kurasecon/deploy /opt/kurasecon/deploy.old
mv /opt/kurasecon/deploy.new /opt/kurasecon/deploy
install -m 644 "$here/nginx/closed.html" /opt/kurasecon/pages/closed.html

say "PostgreSQL"
pgdata=/data/postgresql/18
install -d -m 755 /data/postgresql
install -d -m 700 -o postgres -g postgres "$pgdata"
chown -R postgres:postgres "$pgdata"
[ -f "$pgdata/PG_VERSION" ] || runuser -u postgres -- initdb -D "$pgdata" --encoding=UTF8 --locale=C.UTF-8 --auth-local=peer --auth-host=scram-sha-256 > /dev/null
install -m 600 -o postgres -g postgres "$here/postgresql/pg_hba.conf" "$pgdata/pg_hba.conf"
install -d -m 755 -o postgres -g postgres "$pgdata/conf.d"
install -m 600 -o postgres -g postgres "$here/postgresql/kurasecon.conf" "$pgdata/conf.d/kurasecon.conf"
grep -q "^include_dir = 'conf.d'" "$pgdata/postgresql.conf" || echo "include_dir = 'conf.d'" >> "$pgdata/postgresql.conf"
install -d -m 755 /etc/systemd/system/postgresql.service.d
install -m 644 "$here/postgresql/service.conf" /etc/systemd/system/postgresql.service.d/kurasecon.conf

say "アプリの設定"
# パスワードはサーバーの中で作り、外に出さない。だれも知らなくてよい
secret() { head -c 32 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 32; }
if [ ! -f /etc/kurasecon/medi.env ]; then
  (
    umask 077
    cat > /etc/kurasecon/medi.env << SETTINGS
KURASECON_DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/kurasecon_medi
KURASECON_DATABASE_USER=kurasecon_medi
KURASECON_DATABASE_PASSWORD=$(secret)
KURASECON_DATABASE_POOL=8
KURASECON_IDENTITY_FILE=/data/kurasecon/medi/app/identity.json
KURASECON_FILE_DIRECTORY=/data/kurasecon/medi/app/files
KURASECON_MAX_FILE_BYTES=20971520
DEMO_STAFF_FILE=/data/kurasecon/medi/app/demo-staff.json
SETTINGS
    echo "KURASECON_DEMO_PASSWORD=Demo-$(secret)-1" > /etc/kurasecon/medi-demo.env
  )
fi

say "サービス"
install -m 644 "$here"/systemd/* /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now postgresql.service
systemctl reload postgresql.service
password="$(sed -n 's/^KURASECON_DATABASE_PASSWORD=//p' /etc/kurasecon/medi.env)"
# 標準入力で渡し、プロセスの一覧にパスワードを出さない
runuser -u postgres -- psql -XAtq -v ON_ERROR_STOP=1 << SQL
select 'create role kurasecon_medi login' where not exists (select from pg_roles where rolname = 'kurasecon_medi') \gexec
alter role kurasecon_medi password '$password';
select 'create database kurasecon_medi owner kurasecon_medi' where not exists (select from pg_database where datname = 'kurasecon_medi') \gexec
SQL
systemctl start kurasecon-medi-recover.service
systemctl enable kurasecon-medi-api.service kurasecon-medi-web.service kurasecon-medi-verify.service kurasecon-medi-demo-reset.timer
systemctl start kurasecon-medi-demo-reset.timer

say "本物の AI"
# 鍵は、Mac の set-ai-key.sh で預ける。預けていなければ、アプリの中の代わりの実装で動く
if ! ai_key="$(parameter medi/openai-key 2>&1)"; then
  [[ "$ai_key" == *ParameterNotFound* ]] || { echo "$ai_key" >&2; exit 1; }
  ai_key=""
fi
[[ "$ai_key" =~ ^(sk-[A-Za-z0-9_-]+)?$ ]] || { echo "預けた鍵の形が違います" >&2; exit 1; }
ai_settings=/etc/kurasecon/medi-ai.env
(
  umask 077
  : > "$ai_settings.new"
  [ -z "$ai_key" ] || cat > "$ai_settings.new" << SETTINGS
KURASECON_AI_API_KEY=$ai_key
KURASECON_AI_TRANSCRIPTION_MODEL=gpt-transcribe
KURASECON_AI_MODEL=gpt-6-luna
KURASECON_AI_DAILY_LIMIT=50
KURASECON_AI_DAILY_LIMIT_PER_VISITOR=5
GUIDE_AI_API_KEY=$ai_key
GUIDE_AI_MODEL=gpt-6-luna
SETTINGS
)
if cmp -s "$ai_settings.new" "$ai_settings"; then
  rm "$ai_settings.new"
else
  mv "$ai_settings.new" "$ai_settings"
  # 動いているときだけ、読み直させる
  systemctl try-restart kurasecon-medi-api.service kurasecon-medi-web.service
fi

say "入口"
host="$(parameter medi/host)"
origin="$(parameter medi/origin)"
install -d -m 755 /etc/nginx/kurasecon /var/lib/letsencrypt
install -m 644 "$here/nginx/kurasecon.conf" /etc/nginx/conf.d/00-kurasecon.conf
install -m 644 "$here/nginx/proxy.conf" /etc/nginx/kurasecon/proxy.conf
(
  umask 077
  cat > /etc/nginx/conf.d/01-kurasecon-origin.conf << SECRET
map \$http_x_kurasecon_origin \$kurasecon_medi_from_cloudfront {
    default 0;
    "$(parameter medi/origin-secret)" 1;
}
SECRET
)
# Amazon Linux の見本のサーバーが 80 番を使うので、外す
sed -i '/^    server {/,/^    }/d' /etc/nginx/nginx.conf
systemctl enable nginx.service
if [ ! -f "/etc/letsencrypt/live/$origin/fullchain.pem" ]; then
  rm -f /etc/nginx/conf.d/medi.conf
  nginx -t -q
  systemctl restart nginx.service
  certbot certonly --non-interactive --agree-tos --register-unsafely-without-email --webroot --webroot-path /var/lib/letsencrypt --domain "$origin"
fi
sed -e "s/@HOST@/$host/g" -e "s/@ORIGIN@/$origin/g" "$here/nginx/medi.conf.template" > /etc/nginx/conf.d/medi.conf
install -d -m 755 /etc/letsencrypt/renewal-hooks/deploy
printf '#!/bin/sh\nnginx -t -q && systemctl reload nginx.service\n' > /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
chmod 755 /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
systemctl enable --now certbot-renew.timer
nginx -t -q
systemctl restart nginx.service

say "確認"
systemctl is-active postgresql.service nginx.service certbot-renew.timer kurasecon-medi-demo-reset.timer
free -m | sed -n 1,3p
df -h / /data
echo "SERVER_READY"

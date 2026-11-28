#!/usr/bin/env bash
set -euo pipefail
umask 027
APP=/opt/dental
if ! id dental >/dev/null 2>&1; then useradd --system --home-dir /var/lib/dental --create-home --shell /usr/sbin/nologin dental; fi
install -d -m 750 -o root -g dental "$APP" /etc/dental
install -d -m 750 -o dental -g dental /var/lib/dental/uploads
install -d -m 700 -o root -g root /var/lib/dental/backups
cat >/etc/mysql/mysql.conf.d/dental.cnf <<'MYSQL'
[mysqld]
bind-address=127.0.0.1
mysqlx-bind-address=127.0.0.1
innodb_buffer_pool_size=256M
max_connections=50
default-time-zone='+08:00'
MYSQL
systemctl restart mysql
python3 - <<'PY'
import pathlib,secrets,subprocess
config=pathlib.Path('/etc/dental/dental.env')
if not config.exists():
    password=secrets.token_urlsafe(32)
    sql="CREATE DATABASE IF NOT EXISTS dental CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE USER IF NOT EXISTS 'dental'@'localhost' IDENTIFIED BY '"+password+"'; GRANT ALL PRIVILEGES ON dental.* TO 'dental'@'localhost';"
    subprocess.run(['mysql'],input=sql,text=True,check=True)
    config.write_text('DB_URL=jdbc:mysql://127.0.0.1:3306/dental?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai\nDB_USERNAME=dental\nDB_PASSWORD='+password+'\nBIND_ADDRESS=127.0.0.1\nTZ=Asia/Shanghai\nCOOKIE_SECURE=false\nDEMO_DATA=false\nUPLOAD_DIR=/var/lib/dental/uploads\n')
    config.chmod(0o640)
PY
chown root:dental /etc/dental/dental.env
TABLES=$(mysql -Nse "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='dental'")
if [ "$TABLES" = 0 ]; then
  mysql --default-character-set=utf8mb4 dental < "$APP/import/dental-data.sql"
else
  echo 'Existing dental tables found: import skipped; existing data preserved.'
fi
install -m 644 -o root -g root "$APP/import/app.jar" "$APP/app.jar"
if [ -f "$APP/import/uploads.tar.gz" ]; then
  tar --no-same-owner -xzf "$APP/import/uploads.tar.gz" -C /var/lib/dental/uploads
  chown -R dental:dental /var/lib/dental/uploads
fi
install -d -m 750 -o root -g dental "$APP/source"
tar --no-same-owner -xzf "$APP/import/source.tar.gz" -C "$APP/source"
cat >/etc/systemd/system/dental.service <<'SERVICE'
[Unit]
Description=Dental Clinic Management System
After=network.target mysql.service
Requires=mysql.service
[Service]
Type=simple
User=dental
Group=dental
WorkingDirectory=/var/lib/dental
EnvironmentFile=/etc/dental/dental.env
ExecStart=/usr/bin/java -Xms128m -Xmx512m -XX:MaxMetaspaceSize=192m -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai -jar /opt/dental/app.jar --spring.profiles.active=mysql
Restart=on-failure
RestartSec=5
TimeoutStopSec=30
UMask=0027
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true
ReadWritePaths=/var/lib/dental
[Install]
WantedBy=multi-user.target
SERVICE
cat >/etc/nginx/sites-available/dental <<'NGINX'
server {
    listen 80;
    server_name 47.104.225.222;
    client_max_body_size 12m;
    add_header X-Content-Type-Options nosniff always;
    add_header X-Frame-Options DENY always;
    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 60s;
    }
}
NGINX
ln -sfn /etc/nginx/sites-available/dental /etc/nginx/sites-enabled/dental
if [ -L /etc/nginx/sites-enabled/default ] && [ "$(readlink -f /etc/nginx/sites-enabled/default)" = /etc/nginx/sites-available/default ]; then unlink /etc/nginx/sites-enabled/default; fi
nginx -t
systemctl daemon-reload
systemctl enable mysql nginx dental
systemctl restart dental
systemctl reload nginx
for i in $(seq 1 60); do
  if curl -fsS http://127.0.0.1:8080/api/health; then break; fi
  sleep 1
  if [ "$i" = 60 ]; then journalctl -u dental -n 70 --no-pager; exit 1; fi
done
chmod 700 "$APP/import"
chmod 600 "$APP/import/"*
mysql -Nse "SELECT 'patients',COUNT(*) FROM dental.patient UNION ALL SELECT 'appointments',COUNT(*) FROM dental.appointment UNION ALL SELECT 'medical_records',COUNT(*) FROM dental.medical_record UNION ALL SELECT 'prescriptions',COUNT(*) FROM dental.prescription UNION ALL SELECT 'bills',COUNT(*) FROM dental.bill UNION ALL SELECT 'feedback',COUNT(*) FROM dental.feedback;"
systemctl is-active dental mysql nginx
curl -fsSI http://127.0.0.1/user/ | head -5
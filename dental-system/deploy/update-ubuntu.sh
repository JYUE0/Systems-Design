#!/usr/bin/env bash
set -euo pipefail
umask 077
STAMP=$(date +%Y%m%d-%H%M%S)
BACKUP=/var/lib/dental/backups/$STAMP-workflow
mkdir -p "$BACKUP"
cp -p /opt/dental/app.jar "$BACKUP/app.jar"
mysql -Nse "SELECT COUNT(*) FROM dental.patient;SELECT COUNT(*) FROM dental.appointment;SELECT COUNT(*) FROM dental.bill" > "$BACKUP/counts-before.txt"
changed=0
recover(){ if [ "$changed" = 1 ]; then cp "$BACKUP/app.jar" /opt/dental/app.jar; systemctl restart dental; echo 'Update failed; previous application restored.'; fi; }
trap recover ERR
systemctl stop dental
changed=1
mysqldump --single-transaction --no-tablespaces --set-gtid-purged=OFF dental | gzip > "$BACKUP/dental.sql.gz"
install -m 644 -o root -g root /opt/dental/import/app-new.jar /opt/dental/app.jar.next
mv /opt/dental/app.jar.next /opt/dental/app.jar
systemctl start dental
ready=0
for i in $(seq 1 90); do
 if curl -fsS http://127.0.0.1:8080/api/health > "$BACKUP/health.json" 2>/dev/null; then ready=1; break; fi
 sleep 1
done
[ "$ready" = 1 ]
mysql -Nse "SELECT COUNT(*) FROM dental.patient;SELECT COUNT(*) FROM dental.appointment;SELECT COUNT(*) FROM dental.bill" > "$BACKUP/counts-after.txt"
cmp "$BACKUP/counts-before.txt" "$BACKUP/counts-after.txt"
changed=0
trap - ERR
printf 'BACKUP=%s\n' "$BACKUP"
cat "$BACKUP/health.json"
systemctl is-active dental nginx mysql
sha256sum /opt/dental/app.jar
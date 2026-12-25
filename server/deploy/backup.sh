#!/bin/sh
# Nightly backup. Cron example: 0 2 * * * /opt/jannetra/server/deploy/backup.sh
set -e
umask 077
cd "$(dirname "$0")/.."
OUT=${1:-/var/backups/jannetra}/$(date +%F)
mkdir -p "$OUT"
node -e "const D=require('better-sqlite3');new D('jannetra.db',{readonly:true}).backup(process.argv[1]).then(()=>console.log('database saved'))" "$OUT/jannetra.db"
[ -d uploads ] && cp -r uploads "$OUT/"

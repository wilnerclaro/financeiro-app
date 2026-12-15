#!/bin/sh
set -eu
DEPLOY="$(cd "$(dirname "$0")/.." && pwd)"
PASTA="$DEPLOY/backups"
DESTINO=${BACKUP_DESTINO:-backup-cripto:}
DIAS=${BACKUP_DIAS_NO_DRIVE:-90}
LOG="$HOME/enviar-backup.log"
AVISO=$(sed -n 's/^BACKUP_DRIVE_AVISO_URL=//p' "$DEPLOY/.env" 2>/dev/null | tr -d '"\r')

avisar() {
  [ -n "$AVISO" ] || return 0
  curl -fsS -m 10 --retry 3 -o /dev/null --data-raw "$2" "$AVISO$1" ||
    echo "$(date '+%F %T') não foi possível avisar o monitor do envio" >> "$LOG"
}

if rclone copy "$PASTA" "$DESTINO" --include 'financeiro-*.dump' --log-file "$LOG" --log-level INFO &&
  rclone delete "$DESTINO" --min-age "${DIAS}d" --log-file "$LOG" --log-level INFO; then
  avisar "" "backups enviados ao Drive"
else
  avisar /fail "$(tail -n 20 "$LOG")"
  exit 1
fi

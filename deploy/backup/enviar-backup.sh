#!/bin/sh
set -eu
PASTA="$(cd "$(dirname "$0")/../backups" && pwd)"
DESTINO=${BACKUP_DESTINO:-backup-cripto:}
DIAS=${BACKUP_DIAS_NO_DRIVE:-90}
LOG="$HOME/enviar-backup.log"

rclone copy "$PASTA" "$DESTINO" --include 'financeiro-*.dump' --log-file "$LOG" --log-level INFO
rclone delete "$DESTINO" --min-age "${DIAS}d" --log-file "$LOG" --log-level INFO

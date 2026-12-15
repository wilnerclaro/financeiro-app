#!/bin/sh
set -u
umask 022

PASTA=/backups
HORA=${BACKUP_HORA:-3}
DIAS=${BACKUP_DIAS:-14}
AVISO=${BACKUP_AVISO_URL:-}
export PGPASSWORD="$POSTGRES_PASSWORD"

avisar() {
  [ -n "$AVISO" ] || return 0
  wget -q -T 10 -O /dev/null --post-data "$2" "$AVISO$1" ||
    echo "$(date '+%F %T') não foi possível avisar o monitor do backup" >&2
}

fazer_backup() {
  arquivo="$PASTA/financeiro-$1.dump"
  if erro=$(pg_dump -h postgres -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc -f "$arquivo.parcial" 2>&1); then
    mv "$arquivo.parcial" "$arquivo"
    echo "$(date '+%F %T') backup gravado: $arquivo"
    find "$PASTA" -name 'financeiro-*.dump' -mtime +"$DIAS" -delete
    avisar "" "backup gravado: $arquivo"
  else
    rm -f "$arquivo.parcial"
    echo "$(date '+%F %T') falha no backup: $erro" >&2
    avisar /fail "falha no backup: $erro"
    return 1
  fi
}

if [ "${1:-}" = "agora" ]; then
  fazer_backup "manual-$(date +%F_%H%M%S)"
  exit $?
fi

mkdir -p "$PASTA"
echo "Backup diário a partir das ${HORA}h, guardando ${DIAS} dias em $PASTA"
while true; do
  sleep 600
  hoje=$(date +%F)
  hora_atual=$(date +%H)
  hora_atual=${hora_atual#0}
  if [ "$hora_atual" -ge "$HORA" ] && ! ls "$PASTA"/financeiro-"$hoje"_*.dump > /dev/null 2>&1; then
    fazer_backup "${hoje}_$(date +%H%M)"
  fi
done

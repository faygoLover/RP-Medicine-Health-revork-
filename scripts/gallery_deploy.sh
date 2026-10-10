#!/usr/bin/env bash
# Галерея моделей на домашнем сервере — через общий хаб галерей (../Gallery Hub, там же README и deploy.sh).
#   bash scripts/gallery_deploy.sh push   — выгрузить галерею (после python scripts/gallery_export.py)
#   bash scripts/gallery_deploy.sh pull   — забрать отметки с сервера в docs/model_review.json (потом gen_data.py)
#   bash scripts/gallery_deploy.sh link   — ссылки с ключом
set -euo pipefail
cd "$(dirname "$0")/.."
HUB="../Gallery Hub/deploy.sh"
case "${1:-}" in
push) bash "$HUB" push rpmedicine "$PWD/tools/model_gallery" ;;
pull) bash "$HUB" pull rpmedicine review "$PWD/docs/model_review.json" ;;
link) bash "$HUB" link ;;
*) sed -n 2,5p "$0"; exit 1 ;;
esac

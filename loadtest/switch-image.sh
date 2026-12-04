#!/bin/bash
# 실험 이미지 교체: loadtest/switch-image.sh baseline|improved
set -euo pipefail
cd "$(dirname "$0")"
docker tag "eeum:loadtest-$1" eeum:loadtest
docker compose -f docker-compose.loadtest.yml up -d --no-build --force-recreate app > /dev/null 2>&1
until [ "$(curl -s -o /dev/null -w '%{http_code}' localhost:18080/actuator/health)" = "200" ]; do sleep 1; done
echo "now running eeum:loadtest-$1 ($(docker inspect -f '{{.Image}}' eeum-loadtest-app | cut -c8-19))"

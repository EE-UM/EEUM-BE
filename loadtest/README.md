# 공유 링크 부하 실험 (로컬 전용)

운영 서버·DB·Redis 에 접속하지 않는다. `loadtest` 프로파일 단독으로 띄우며, 외부 연동(Discord, Anthropic, Apple Music, 메일, OIDC)은
모두 `127.0.0.1:9` 더미로 막혀 있다. 설정: `config/application-loadtest.yml` (비밀 값 없음).

## 환경

| 서비스 | 내용 | 호스트 포트 |
|---|---|---|
| app | 운영과 같은 `Dockerfile`(`-Xmx128m -Xms64m`), 운영 OOM 옵션, CPU 2 / 메모리 2GiB(t3.small), GC 명시 | 18080 |
| mysql | 8.4.8, utf8mb4_0900_ai_ci, 스키마는 앱 기동 시 Flyway | 13306 |
| redis | 7-alpine | 16379 |

nginx 는 넣지 않았다 (운영 IP rate limit 10r/s 가 단일 k6 부하를 막으므로 앱 직접 호출).

## 실행

```bash
./gradlew clean bootJar                      # 저장소 루트에서
cd loadtest
docker compose -f docker-compose.loadtest.yml up -d --build
curl localhost:18080/actuator/health

# GC 를 바꿀 때 (운영 jcmd VM.flags 결과에 맞춘다, 기본 G1)
GC_OPTION=-XX:+UseSerialGC docker compose -f docker-compose.loadtest.yml up -d --force-recreate app

# GC 확인
docker exec eeum-loadtest-app jcmd 1 VM.flags | tr ' ' '\n' | grep GC

# 정리 (DB 볼륨까지 삭제)
docker compose -f docker-compose.loadtest.yml down -v
```

- GC 로그: `logs/gc-1.log` (앱은 컨테이너 PID 1. 컨테이너 안에서 실행한 jcmd 등은 다른 PID 파일에 쓴다)
- mysql 클라이언트로 한국어를 넣을 때는 `--default-character-set=utf8mb4` 필수 (없으면 깨진다)

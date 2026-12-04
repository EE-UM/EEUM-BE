// 공유 링크 부하 실험 k6 시나리오 (웹 /p/{id} 비로그인 + iOS API /posts/{id} 로그인)
//
// 환경 변수
//   WEB_POST, WEB_RPS   웹 대상 글 id, 초당 요청 수 (RPS 0 이면 웹 부하 없음)
//   API_POST, API_RPS   API 대상 글 id, 초당 요청 수 (RPS 0 이면 API 부하 없음)
//   WEB_WARMUP_RPS      워밍업 구간 웹 RPS (기본 WEB_RPS)
//   WARMUP, DURATION    워밍업(집계 제외), 측정 구간 길이 (예: 2m, 3m)
//   BASE_URL            기본 http://localhost:18080
//
// 핵심 설계
//   1) constant-arrival-rate: "초당 N개 요청"을 고정한다. 서버가 느려져도 요청 수가 줄지 않으므로
//      (닫힌 모델인 VU 고정 방식과 달리) 실제 사용자 유입처럼 느려짐이 지연·적체로 그대로 드러난다.
//   2) warmup / measure 시나리오 분리: 같은 부하를 이어서 걸되, 집계는 measure 태그만 본다.
//   3) 서브메트릭: thresholds 에 {scenario:...} 필터를 걸어야 summary-export 에 시나리오별 값이 나온다
//      (임계값 자체는 항상 통과하는 값으로 둔다 — 판정이 아니라 집계용).
import http from 'k6/http';
import { check } from 'k6';
import crypto from 'k6/crypto';
import encoding from 'k6/encoding';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:18080';
const WEB_POST = __ENV.WEB_POST || '1002000';
const WEB_RPS = parseInt(__ENV.WEB_RPS || '0', 10);
// 워밍업 구간만 다른 RPS 로 (예: 5 로 데운 뒤 측정 구간에 10 으로 급증). 기본은 WEB_RPS 와 같음
const WEB_WARMUP_RPS = parseInt(__ENV.WEB_WARMUP_RPS || String(WEB_RPS), 10);
const API_POST = __ENV.API_POST || '1000050';
const API_RPS = parseInt(__ENV.API_RPS || '0', 10);
const WARMUP = __ENV.WARMUP || '2m';
const DURATION = __ENV.DURATION || '3m';

// application-loadtest.yml 의 app.auth.token-secret 과 같아야 한다 (실험용 키, 비밀 아님)
const JWT_SECRET = 'loadtest-jwt-secret-0123456789-abcdefghijklmnopqrstuvwxyz';
const API_USER_ID = 500;

function jwt(payload) {
  const enc = (obj) => encoding.b64encode(JSON.stringify(obj), 'rawurl');
  const unsigned = `${enc({ alg: 'HS256', typ: 'JWT' })}.${enc(payload)}`;
  const sig = crypto.hmac('sha256', JWT_SECRET, unsigned, 'base64rawurl');
  return `${unsigned}.${sig}`;
}

const API_TOKEN = jwt({
  category: 'access',
  userId: API_USER_ID,
  email: `loadtest${API_USER_ID}@example.com`,
  username: `kakao_lt${API_USER_ID}`,
  role: 'ROLE_USER',
  iat: Math.floor(Date.now() / 1000),
});

function arrival(exec, rate, startTime, duration, kind) {
  return {
    executor: 'constant-arrival-rate',
    exec,
    rate,
    timeUnit: '1s',
    duration,
    startTime,
    // 동시에 처리 중인 요청 수 = RPS × 응답시간. 응답이 느려지면 VU 가 더 필요하다.
    // maxVUs 까지 다 써도 부족하면 k6 는 요청을 못 보내고 dropped_iterations 로 센다 → 측정 무효 신호.
    preAllocatedVUs: Math.max(5, rate * 2),
    maxVUs: Math.max(50, rate * 30),
    tags: { path: kind },
  };
}

const scenarios = {};
const thresholds = {};
const phases = [['warmup', '0s', WARMUP], ['measure', WARMUP, DURATION]];
for (const [phase, start, dur] of phases) {
  const webRate = phase === 'warmup' ? WEB_WARMUP_RPS : WEB_RPS;
  if (webRate > 0) scenarios[`web_${phase}`] = arrival('web', webRate, start, dur, 'web');
  if (API_RPS > 0) scenarios[`api_${phase}`] = arrival('api', API_RPS, start, dur, 'api');
}
for (const name of Object.keys(scenarios).filter((s) => s.endsWith('_measure'))) {
  thresholds[`http_req_duration{scenario:${name}}`] = ['max>=0'];
  thresholds[`http_req_failed{scenario:${name}}`] = ['rate>=0'];
  thresholds[`http_reqs{scenario:${name}}`] = ['count>=0'];
  thresholds[`data_received{scenario:${name}}`] = ['count>=0'];
  thresholds[`dropped_iterations{scenario:${name}}`] = ['count>=0'];
  thresholds[`iterations{scenario:${name}}`] = ['count>=0'];
}

export const options = {
  scenarios,
  thresholds,
  // 본문은 크기만 세고 버린다 (4MB HTML 을 k6 메모리에 쌓지 않기 위해). 상태코드 검증에는 영향 없음.
  discardResponseBodies: true,
  summaryTrendStats: ['min', 'med', 'avg', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function web() {
  const res = http.get(`${BASE_URL}/p/${WEB_POST}`, {
    headers: { 'Accept-Encoding': 'gzip' },
    tags: { name: 'web_post', n: WEB_POST },
  });
  check(res, { 'web 200': (r) => r.status === 200 });
}

export function api() {
  const res = http.get(`${BASE_URL}/posts/${API_POST}`, {
    headers: { Authorization: `Bearer ${API_TOKEN}` },
    tags: { name: 'api_post', n: API_POST },
  });
  check(res, { 'api 200': (r) => r.status === 200 });
}

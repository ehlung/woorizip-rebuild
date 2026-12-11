// 서버를 부르는 E2E 흐름(e2e/server-flows)이 로그인할 계정을 가입 API로 만든다(docs/plans/app.md PR 3-1).
// 쓰는 법: API_LOG=<API 서버 로그 파일> node e2e/create-account.js   (apps/mobile에서)
//
// - API 서버는 local 프로필로 켜 두고 출력을 API_LOG 파일로 남긴다. local 프로필은 메일을 보내지 않고 본문을 로그에
//   "가짜 메일 발송"으로 쓴다(apps/api의 FakeMailGateway). 가입 인증 코드를 그 로그에서 읽는다.
// - 계정은 MAESTRO_E2E_EMAIL, MAESTRO_E2E_PASSWORD, MAESTRO_E2E_NICKNAME으로 만든다. Maestro 흐름도 같은 변수를 읽는다
//   (MAESTRO_로 시작하는 셸 환경 변수는 흐름에서 쓸 수 있다, Maestro 문서 "Parameters and constants").
// - 화면 크기는 크게로 만든다. 기본(보통)과 달라야 로그인할 때 계정의 단계가 적용됐는지 흐름에서 보인다.
// - 그 계정으로 이미 로그인되면 아무것도 하지 않는다. 로컬에서 여러 번 돌려도 된다.
// - 서버 주소는 E2E_API_URL(기본 http://localhost:8080). 에뮬레이터가 아니라 이 컴퓨터에서 부르므로 10.0.2.2가 아니다.
const fs = require('node:fs');

const api = (process.env.E2E_API_URL ?? 'http://localhost:8080').replace(/\/+$/, '');

// local 프로필로 켠 이 컴퓨터의 서버만 부른다. 다른 서버를 가리키면 그 서버에 로그인 실패 기록과 가입 메일 요청이 남으므로
// 주소가 localhost, 127.0.0.1, 10.0.2.2(에뮬레이터에서 본 이 컴퓨터)가 아니면 멈춘다.
const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '10.0.2.2']);
if (!LOCAL_HOSTS.has(new URL(api).hostname)) {
  fail(`E2E 계정은 이 컴퓨터의 서버에만 만듭니다. E2E_API_URL을 확인하세요: ${api}`);
}
// 린트(expo/no-dynamic-env-var)가 process.env를 이름 변수로 읽지 못하게 해서 값을 하나씩 넘긴다.
const email = required('MAESTRO_E2E_EMAIL', process.env.MAESTRO_E2E_EMAIL);
const password = required('MAESTRO_E2E_PASSWORD', process.env.MAESTRO_E2E_PASSWORD);
const nickname = required('MAESTRO_E2E_NICKNAME', process.env.MAESTRO_E2E_NICKNAME);
const log = required('API_LOG', process.env.API_LOG);

const CONSENTS = ['TERMS_OF_SERVICE', 'PRIVACY_POLICY', 'AI_DATA_TRANSFER', 'AGE_14_OR_OLDER'];

function required(name, value) {
  if (value === undefined || value.length === 0) {
    fail(`${name}을 주세요(README의 "서버를 띄우는 Android E2E").`);
  }
  return value;
}

function fail(message) {
  console.error(message);
  process.exit(1);
}

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function post(path, body) {
  const response = await fetch(`${api}${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  const text = await response.text();
  return { status: response.status, data: text.length > 0 ? JSON.parse(text) : undefined };
}

/** 서버가 뜰 때까지 기다린다. CI에서는 에뮬레이터를 켜는 동안 서버가 뜬다. */
async function waitForServer(timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    try {
      const response = await fetch(`${api}/actuator/health`);
      if (response.ok) {
        return;
      }
    } catch {
      // 아직 포트가 열리지 않았다.
    }
    if (Date.now() > deadline) {
      fail(`API 서버(${api})가 ${timeoutMs / 1000}초 안에 뜨지 않았습니다. 서버 로그: ${log}`);
    }
    await pause(2000);
  }
}

/** 요청한 뒤(offset 이후) 로그에 쓰인, 그 주소로 보낸 가짜 메일의 인증 코드. 메일은 커밋 뒤 다른 스레드에서 보낸다. */
async function readCode(offset, timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  // 서버는 이메일을 소문자로 바꿔 저장하고 그 주소로 보낸다(apps/api의 Emails.normalize).
  const marker = `가짜 메일 발송: to=${email.trim().toLowerCase()},`;
  for (;;) {
    const text = fs.readFileSync(log, 'utf8').slice(offset);
    const at = text.lastIndexOf(marker);
    const code = at >= 0 ? /인증 코드: (\d{6})/.exec(text.slice(at)) : null;
    if (code !== null) {
      return code[1];
    }
    if (Date.now() > deadline) {
      fail(`${log}에서 ${email}로 보낸 인증 코드를 찾지 못했습니다. 이미 가입된 이메일이면 코드 대신 안내 메일이 갑니다.`);
    }
    await pause(500);
  }
}

async function main() {
  if (!fs.existsSync(log)) {
    fail(`API 서버 로그 파일이 없습니다: ${log}`);
  }
  await waitForServer(180_000);

  const existing = await post('/auth/login', { email, password });
  if (existing.status === 200) {
    console.log(`E2E 계정이 이미 있다(${email})`);
    return;
  }

  // 로그에서 이번 요청 뒤에 쓰인 부분만 본다.
  const offset = fs.statSync(log).size;
  const requested = await post('/auth/signup/email-code', { email });
  if (requested.status !== 202) {
    fail(`가입 코드를 요청하지 못했습니다(${requested.status}): ${JSON.stringify(requested.data)}`);
  }
  const code = await readCode(offset, 30_000);

  const verified = await post('/auth/signup/email-code/verify', { email, code });
  if (verified.status !== 200) {
    fail(`가입 코드를 확인하지 못했습니다(${verified.status}): ${JSON.stringify(verified.data)}`);
  }

  const signedUp = await post('/auth/signup', {
    signupToken: verified.data.signupToken,
    password,
    nickname,
    screenSize: 'LARGE',
    consents: CONSENTS,
  });
  if (signedUp.status !== 201) {
    fail(`가입하지 못했습니다(${signedUp.status}): ${JSON.stringify(signedUp.data)}`);
  }

  const login = await post('/auth/login', { email, password });
  if (login.status !== 200) {
    fail(`만든 계정으로 로그인하지 못했습니다(${login.status}): ${JSON.stringify(login.data)}`);
  }
  console.log(`E2E 계정을 만들었다(${email}, 화면 크기 크게)`);
}

main().catch((error) => fail(String(error?.stack ?? error)));

# 자가 진단 중계 서버 (relay)

테스터가 설정 > 디버그 > 자가 진단에서 검사를 돌리면, 앱이 보고서를 이 서버로 보냅니다. 서버는 보고서와 스크린샷을
`selftest-reports` 브랜치에 커밋하고, Claude API로 짧은 한국어 요약을 붙여 GitHub 이슈를 엽니다.
GitHub 토큰과 Anthropic API 키는 이 서버(Cloudflare Worker의 secret)에만 있고, APK에는 들어가지 않습니다.

같은 기기의 이전 빌드 보고서가 있으면 둘을 비교해 나빠진 항목의 표를 붙이고, 요약에는 의심되는 원인도 적습니다(아래 "이전 빌드와 비교").

테스터가 설정 > 의견·문제 보내기에서 쓴 글과 사진도 같은 서버로 와서 `feedback/` 폴더와 `[feedback]` 이슈가 됩니다(요약 없음, 하루 40개).

## 안전장치

- 앱 키(`X-Siren-Key`)가 없으면 거절합니다. 앱 키는 APK를 풀면 보이므로 장난 방지용일 뿐이고, 실제 보호는 아래 한도입니다.
- 하루(한국 시각) 보고서 30개, 폰 모델별 10개까지 (`wrangler.toml`의 `MAX_REPORTS_PER_DAY`, `MAX_REPORTS_PER_MODEL_PER_DAY`).
- Claude 요약은 한 달 20달러까지 (`MAX_API_USD_PER_MONTH`). 넘으면 요약 없이 보고서만 올라갑니다.
  쓴 금액은 `selftest-reports` 브랜치의 `usage/<YYYY-MM>.json`에 기록됩니다. Anthropic 콘솔의 월 한도도 함께 걸어 두세요.
- 요약 모델은 `claude-opus-5-5`, effort low. 보고서 하나에 대략 5~18센트입니다(2026년 12월에 쓴 금액으로 계산). `SUMMARY_MODEL`을
  `claude-haiku-5-5`로 바꾸면 1센트 아래로 내려갑니다.
- 보고서 크기, 스크린샷 수(24장), 그림 형식(JPEG/PNG/WebP)을 검사합니다.
- 토큰, Bearer 헤더, JWT, 이메일, 쿠키 값, 32자리 Client ID, Spotify 사용자 ID, 긴 불투명 문자열은 앱에서 한 번,
  서버에서 한 번 더 `‹hidden›` 등으로 바꿉니다. 블루투스 기기 이름은 앱에서 가립니다.

## 이전 빌드와 비교 (`src/compare.js`)

- **무엇과**: 같은 기기 모델, 같은 앱(Siren / Siren Next)의 더 낮은 버전 가운데 가장 새것의 마지막 보고서. 같은 버전을 다시 보낸 것이나
  더 새 버전은 비교 대상이 아닙니다. 그 앞 빌드 하나도 함께 읽어, 전에도 있던 WARN인지와 시간이 원래 들쭉날쭉한지 봅니다.
- **나빠진 것**(코드가 정함, Claude가 아님): WARN·FAIL로 바뀐 검사, 오른 숫자(느린 프레임, p95·p99, 첫 화면·홈 목록, 가사 화면, 앱 꺼짐·ANR,
  재생 중 멈춤), 2배 이상이면서 0.5초 넘게 느려진 검사. 기준은 `MEASURES`와 `compareReports`에 있습니다.
- 잰 프레임이 1,000장보다 적거나 시작이 20초를 넘으면 "빌드 때문이라고 보기 어려운 숫자"로 따로 적습니다.
- 이전 빌드에 없던 검사가 WARN·FAIL이면 나빠진 것과 따로 적습니다(전 값이 없어 이번 빌드 탓인지 알 수 없음).
- 표는 보고서 폴더의 `README.md`와 이슈에 들어갑니다. API 키나 예산이 없어도 나옵니다.
- **의심 원인**: 요약을 만드는 같은 Claude 요청에 비교 결과와 두 빌드 사이의 커밋 제목을 함께 넣어 `summary.md` 끝에 적습니다. 빌드의 커밋은
  `u1-shots` 브랜치의 `next/index.tsv`(`BUILDS_BRANCH`)에서 찾습니다. 커밋 제목만 보고 짐작한 것이라 확인이 필요합니다.
- 보고서가 길면 뒤를 자르는 대신 모든 검사를 한 줄씩 두고, 바뀌지 않은 검사의 자세한 기록만 줄입니다. 전체 글자 수 상한은 그대로입니다
  (`SUMMARY_MAX_INPUT_CHARS`).
- 앱이 쓰는 말 가운데 Claude가 잘못 읽기 쉬운 것은 `src/index.js`의 `SYSTEM`에 뜻을 적어 둡니다(예: YouTube Music의 "account taken"은
  YouTube가 로그인을 받아들였다는 뜻).
- 비교가 실패하면 비교 없이 전처럼 올라갑니다.

## 처음 설정 (사용자가 할 일)

1. **Cloudflare 계정** (무료): https://dash.cloudflare.com/sign-up 에서 가입합니다.
   - 왼쪽 메뉴 **Workers & Pages**를 한 번 열어 `*.workers.dev` 하위 도메인이 만들어지게 합니다.
   - 오른쪽 위 계정 메뉴의 **Account ID**를 복사합니다 (Workers & Pages 화면 오른쪽에도 있음).
   - **My Profile > API Tokens > Create Token > "Edit Cloudflare Workers" 템플릿**으로 토큰을 만들고 복사합니다.
2. **GitHub fine-grained 토큰**: https://github.com/settings/personal-access-tokens/new
   - Repository access: **Only select repositories > IHAIVAL/siren**
   - Permissions: **Contents: Read and write**, **Issues: Read and write**
   - 만료일은 원하는 대로 (만료되면 새로 만들어 같은 이름의 secret만 바꾸면 됩니다).
3. **Anthropic API 키**: https://console.anthropic.com/settings/keys 에서 만듭니다.
   - **Settings > Limits**에서 월 사용 한도를 걸어 두면 안전합니다 (예: 20달러).
4. **GitHub 저장소 secret** 넣기: https://github.com/IHAIVAL/siren/settings/secrets/actions > New repository secret
   - `CLOUDFLARE_API_TOKEN` = 1의 토큰
   - `CLOUDFLARE_ACCOUNT_ID` = 1의 Account ID
   - `RELAY_GITHUB_TOKEN` = 2의 토큰
   - `ANTHROPIC_API_KEY` = 3의 키 (없으면 요약 없이 동작)

그다음 `selftest-relay` 워크플로가 다시 돌면 서버가 배포되고, 다음 APK 빌드부터 앱에 중계 주소가 들어갑니다.

## 개발

```
cd relay
npm ci
npm test                                   # GitHub·Claude API 흉내로 전체 흐름 테스트
npx wrangler deploy --dry-run --outdir dist   # 번들 확인
```

배포는 `.github/workflows/selftest-relay.yml`이 합니다. 앱 쪽 코드는 `app/src/main/java/com/oneuibook/prism/SelfTest.kt`의
`viaRelay`, 주소와 키는 빌드 때 `debug-apk.yml`이 `BuildConfig.SELFTEST_RELAY_URL/KEY`로 넣습니다.

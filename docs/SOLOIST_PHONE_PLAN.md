# 폰에서 Soloist로 Spotify 무손실 (조사와 시험 앱 계획)

2026-12-26 KST, 계획 스레드(Fable, 브랜치 `claude/project-thread-ctl9ej`, 기준 `main` @ `e147d0a`). 이 스레드는 코드를 쓰지 않음.
**12-26 저녁부터 이 문서는 시험 앱을 만드는 코드 스레드가 이어 고침**(브랜치 `claude/project-thread-t4bddi`). 만들면서 달라진 것은 §10.7에 모으고, 틀렸던 곳은 그 자리에서 고치고 "고침"이라고 적음.
**12-26 밤: 시험이 통과해(§10.6) 문서가 계획 스레드로 돌아옴**(`claude/project-thread-ctl9ej`, 코드 스레드의 `0572e41`에서 이어 씀). 사용자가 Siren에 넣기로 했고(§12), 그 계획과 단계별 지시서는 **`docs/SOLOIST_PHONE_SIREN_PLAN.md`**. 이 문서는 조사와 시험 앱의 기록으로 남김.
PC 쪽 계획은 `docs/SOLOIST_PLAN.md`(브랜치 `claude/project-thread-hjonvn`, 사본 `/mnt/project-files/soloist/`). 약관 원문 인용은 그 문서 §2에 있고 여기서는 폰에서 달라지는 것만 적음.

- 사용자 요청(12-26 14:24 KST): "모바일 무손실 어디까지 했지", "리눅스 솔로이스트는". 코디네이터의 "Square가 어떻게 했는지 코드를 읽고, 폴드 울트라에서 되는지만 보는 작은 시험 앱부터 만들어 볼까요?"에 "ㅇㅇㅇ"(14:26 KST).
- 이 문서가 하는 일: 남들이 한 방법을 읽고(코드는 가져오지 않음), 루팅 없이 되는지 따지고, **Siren과 따로인 시험 앱**의 지시서를 씀(§10). Siren에는 아무것도 넣지 않음. 넣을지는 시험 뒤 사용자가 정함(§12).

## 1. 결론

1. **될 가능성이 높음(열에 일곱여덟).** 12-23 계획 §8의 "루트 권한이 필요해 보임"은 틀렸음. Square(안드로이드 앱, GPL)가 11월 16일부터 **루팅 없이** Spotify의 리눅스용 Soloist를 앱 안에서 돌려 무손실을 재생하고 있고, 11월 20일에 Android 17용으로도 고쳤음. Android 17의 보안 규칙 원문을 읽어 보니 그 방법이 기대는 허용 두 가지가 Siren과 같은 조건(targetSdk 37)에서도 그대로 있음(§4).
2. **남은 의문 셋.** ① 삼성(One UI 9.0)이 따로 막는 것이 있는지: 삼성 폰에서 됐다는 기록도 안 됐다는 기록도 못 찾음. ② Square의 코드를 가져오지 않고 새로 쓰므로 첫 빌드에 바로 되지 않을 수 있음(두세 번 오갈 것으로 봄). ③ 얼마나 오래 갈지: Spotify가 지원하지 않는 환경이라 언제든 막히거나 새 Soloist에서 깨질 수 있음.
3. **소리.** Soloist는 리눅스에서 원본 샘플레이트 그대로, 32비트 부동소수점으로 소리를 내보냄(Spotify 문서). 24비트 정수는 그 형식에 손실 없이 담기므로, 음량과 음량 평준화를 Soloist에서 건드리지 않게 하면 **24비트/44.1kHz가 앱까지 그대로** 올 수 있음. 시험 앱이 소리를 저장하지 않고 확인함(§5).
4. **로듐까지.** 앱에서 DAC까지는 Siren의 "유선 무손실"(W2)이 가는 길과 같음. 폴드 울트라는 로듐에 44.1kHz 출력을 내줌(12-24 확인). 다만 W2 자체가 아직 실기기에서 들어 본 적이 없고, 이 폰은 로듐에 비트 퍼펙트를 내주지 않음. 그래서 "리샘플 없이 24비트/44.1kHz"는 가능해 보이고 **"비트 단위로 같다"는 약속할 수 없음**.
5. **약관.** 안드로이드에서 쓰지 말라는 문장은 없음. 지원 대상도 아님(Linux, Apple Silicon Mac, x86_64 Windows만). 파일을 고치지 않고, 나눠 주지 않고, 키를 보관하지 않고, Spotify의 수집을 막지 않고, 소리를 저장하지 않는 한 금지 문장에 걸리지 않는다고 읽음. 이 읽기는 Spotify의 답이 아니라 내 판단(§6).
6. **값.** 앱에 리눅스 기본 라이브러리(glibc 등 약 3MB, LGPL)를 넣어야 하고, Soloist는 약 13MB를 받아야 하며(Square의 안내문), 90일마다 새로 받아야 함. 메모리와 배터리는 모름: 시험 앱이 잼(§7).
7. **다음.** 시험 앱(M0)을 코드 스레드가 만듦. 지시서 §10, 사용자에게 부탁할 확인 §11.

## 2. 12-23 계획 §8에서 달라진 것

| 12-23에 적은 것 | 지금 |
|---|---|
| "64비트 폰에서 돌리는 방법은 루트 권한의 Linux 환경" | 틀림. 루트 없이 앱의 자식 프로세스로 돌리는 방법이 있고 실제 앱에 들어가 있음(§3) |
| "앱에 그 파일을 넣으면 재배포 금지에 걸림" | 그대로. 그래서 PC처럼 사용자가 누를 때 Spotify 서버에서 받음 |
| "Spotify가 Android용을 내놓지 않음" | 그대로. 문서의 지원 목록에 Android는 없음(12-26 다시 읽음) |
| "Siren 폰·워치에는 넣지 않음" | 폰은 시험 뒤 사용자가 다시 정함. 워치는 그대로 안 함 |

## 3. 남들이 한 방법 (방식만 읽음, 코드는 가져오지 않음)

### 3.1 Square (`github.com/Lelonio/Square`, GPL-3.0-or-later, 12-24의 커밋 `d4a6243`까지 읽음)

Spotify(librespot)와 YouTube Music을 재생하는 비공식 앱. Soloist는 고를 수 있는 둘째 재생기("experimental, 64-bit phones"). targetSdk 35.

- **루트도 proot도 없음.** Spotify의 리눅스 arm64용 Soloist를 고치지 않고 앱의 자식 프로세스로 실행. 리눅스 프로그램이 필요로 하는 glibc 2.41(Debian 13)의 파일 몇 개를 APK에 네이티브 라이브러리로 넣음(모두 약 3MB).
- **내려받은 파일 실행.** targetSdk 29 이상인 앱은 자기 데이터 폴더의 파일을 실행(`exec`)할 수 없음. 그래서 APK에 든 작은 실행기가 Soloist 파일을 메모리 파일(memfd)에 옮겨 직접 메모리에 올리고, glibc의 로더로 넘어감. 처음(11-16)에는 targetSdk를 28로 내렸다가 하루 뒤 이 방법으로 35로 되돌림. 11-20 "Run Soloist on Android 17": Android 17이 메모리 파일을 경로로 다시 여는 것을 막아, 가진 디스크립터에서 바로 올리게 고침.
- **앱 샌드박스가 막는 시스템 호출.** `set_robust_list`, `rseq`, `clone3`, `accept` 넷에서 프로세스가 죽는다고 적음. glibc의 해당 자리를 바이트 단위로 고치고, 그 밖의 것은 신호(SIGSYS)를 받아 "없는 호출"로 돌려주는 작은 라이브러리를 둠.
- **소리.** Soloist는 PulseAudio 라이브러리를 스스로 불러 씀. 안드로이드에는 PulseAudio가 없어서, Soloist가 부르는 함수만 가진 대역 라이브러리를 만들어 소리(PCM)를 앱으로 넘기고 앱이 자기 출력으로 재생. 효과를 모두 끈 동안은 부동소수점 그대로 내보냄(11-17 "keep its lossless audio whole").
- **페어링.** Soloist는 샌드박스 안에서 자기 IPv4 주소를 못 찾아 기기 알림(mDNS)을 못 함. 앱이 Soloist의 상세 로그에서 포트와 경로를 읽어 안드로이드의 NsdManager로 대신 알림. 그 뒤 같은 Wi-Fi에 있는 폰이나 PC의 Spotify 앱 기기 목록에서 고르면 로그인됨(한 번만. 같은 폰의 Spotify 앱으로도 되는지는 적혀 있지 않음).
- **그 밖.** DNS 서버 목록을 파일로 써 주고 glibc가 그 파일을 읽게 함. 인증서 묶음은 안드로이드의 것을 한 파일로 모아 줌.
- **겪은 일(커밋과 이슈).** 커널 4.18 미만에서 시작 실패(고침, 폴드 울트라와 무관). 화웨이 EMUI에서 glibc 오류 보고 하나. 네트워크 없이 시작한 Soloist는 나중에도 로그인을 안 해서 다시 띄움. Soloist 2.0.0에서 읽던 로그 줄이 없어져 고침. Spotify가 같은 Soloist를 하루 두 번쯤 다시 올림.
- **삼성.** "Soloist"가 들어간 이슈 18개를 봤는데 삼성 폰이나 One UI에 대한 것은 되든 안 되든 없음.

Square가 하지만 **우리는 하지 않을 것**: 키를 앱이 파일로 보관하고 명령줄(`-k`)로 넘기는 것 / 음질을 Soloist의 내부 설정 파일이나 Spotify의 문서에 없는 서비스로 바꾸는 것 / Soloist의 크래시 리포터를 띄우지 않는 것 / 하루 한 번 스스로 새 파일을 받는 것 / Soloist 파일 안의 글자를 뽑아 보는 것 / 문서에 없는 소켓 명령.

### 3.2 MusicAssistantServer-on_Android PR #8 (11-01 병합)

proot(Termux의 것, 소스에서 빌드) + Ubuntu 24.04 묶음 + 진짜 PulseAudio(pipe sink). 에뮬레이터(API 34)에서 가짜 키로 20~25초 떠 있는 것까지만 봄. mDNS 검색에 답이 없었고(원인으로 안드로이드 11부터 막힌 netlink를 의심), 실제 재생 기록은 없음. Square의 방법보다 무겁고(묶음 16MB 이상, 프로세스 여럿, 모든 시스템 호출을 가로챔) 증명된 것이 적어 **고르지 않음**.

## 4. 루팅 없이 되는가

근거로 읽은 것: Android 17의 SELinux 정책과 시스템 호출 허용 목록(AOSP를 그대로 싣는 LineageOS 미러의 `lineage-24.2`, 10-06 커밋. `source.android.com`은 이 작업 환경에서 막혀 있음). **삼성이 자기 정책으로 더 막는지는 원문을 볼 수 없어 모름**: 시험 앱이 답함.

| 항목 | 판단 | 근거 | 시험 앱 단계 |
|---|---|---|---|
| 내려받은 프로그램 실행 | **됨(실행기 필요)** | 데이터 폴더 파일의 `exec`은 targetSdk 29부터 금지(`neverallow … app_data_file … execute_no_trans`). APK의 네이티브 라이브러리 폴더에 든 것은 실행 가능. 데이터 폴더 파일을 **코드로 메모리에 올리는 것**은 모든 일반 앱에 허용(`allow untrusted_app_all app_data_file:file { r_file_perms execute }`, 쓰면 기록만 남김). 메모리 파일도 올릴 수 있음(`allow $1 appdomain_tmpfs:file { execute getattr map read write }`, 새 종류 `memfd_file`도 같음). 둘 다 `open`은 없음: Square가 Android 17에서 겪은 그대로 | 1, 2 |
| targetSdk 37이라서 달라지는 것 | **없어 보임** | 37 전용 도메인(`untrusted_app`)과 34~36용(`untrusted_app_34`)의 차이는 ashmem 관련 둘뿐. 위 허용은 공통 규칙에 있음. Square는 35로만 확인했으므로 37은 우리가 처음 | 1 |
| 시스템 호출 필터 | **넘을 수 있음** | Android 12~17의 허용 목록에 `set_robust_list`, `rseq`, `accept`가 없음(막으면 SIGSYS). `clone3`는 Android 14부터 허용 목록에 있음(12, 13에는 없음). `rseq`는 환경 변수로 끄고, `accept`는 신호 처리기가 `accept4`로 대신 불러 줌. **고침(12-26)**: `set_robust_list`는 "없는 호출이면 그냥 넘어간다"가 틀렸음. glibc 2.41은 새 스레드와 fork한 자식마다 **모든 신호를 막은 채** 부르므로 처리기가 못 돌고 프로세스가 죽음. `libc.so.6`의 그 두 자리도 고쳐야 함(§10.3). Google의 Android 17 이미지에서 필터를 꺼내 실제 ARM 기계에 걸고 확인 | 1 |
| glibc | **넣어야 함** | Spotify 문서: arm64 빌드는 Debian Trixie(glibc 2.41)에서 주로 시험. 안드로이드의 libc(bionic)로는 못 돌림 | 1 |
| 소리 | **대역 라이브러리 필요** | Spotify 문서: PipeWire를 먼저 시도하고 안 되면 PulseAudio. 둘 다 안드로이드에 없음 | 1, 5 |
| DNS와 인증서 | **준비해 줘야 함** | 안드로이드에는 `/etc/resolv.conf`도 리눅스식 인증서 묶음도 없음 | 2, 4 |
| 기기 알림(페어링) | **앱이 대신** | glibc의 주소 조회는 안드로이드 11부터 막힌 netlink에 기댐. NsdManager로 대신 알림. Android 17에서 targetSdk 37 앱은 `ACCESS_LOCAL_NETWORK` 권한을 받아야 같은 Wi-Fi와 통신함(Siren은 이미 선언) | 4 |
| 자식 프로세스 제한 | **괜찮아 보임** | Android 소스(`PhantomProcessList`, `ActivityManagerService.checkExcessivePowerUsage`): 앱의 자식 프로세스가 기기 전체 32개를 넘으면 부모 앱의 우선순위가 낮은 쪽부터 죽이고, CPU를 많이 쓴다고 죽이는 것은 부모 앱이 뒤로 물러난 상태일 때만. Soloist는 1~2개이고 재생 중에는 미디어 포그라운드 서비스가 떠 있어 둘 다 비켜 감. 삼성이 값을 바꿨는지는 모름 | 6 |
| Android 12, 13 | **따로 손봐야 함** | `clone3`가 막혀 있어 glibc를 고쳐야 함(Square의 방법). Siren의 minSdk는 31. 넣게 되면 "Android 14 이상에서만"으로 시작하는 것이 간단 | 시험 범위 밖 |

정책 파일이 말해 주지 않는 것: 삼성의 추가 규칙, Play Protect나 삼성 "보안 위험 자동 차단"이 이런 APK를 어떻게 보는지, 폴드 울트라의 커널(6.1로 알려짐)에서 메모리 파일이 어느 종류로 다뤄지는지. 모두 1단계 결과가 말해 줌.

## 5. 소리: 어디로 나오고, 그대로인가

- **Soloist가 내보내는 것** (Spotify 문서 "Audio output"): "Soloist requests the source sample rate from the audio system and does not perform internal resampling." "Soloist sends 32-bit floating-point PCM to PipeWire and PulseAudio on Linux". Spotify 무손실은 최대 24비트/44.1kHz FLAC.
- **그대로 올 조건.** 32비트 부동소수점은 24비트 정수를 정확히 담음. Soloist가 소리 크기를 바꾸지 않으면 되돌릴 수 있음: `--volume-passthrough`("Soloist reports volume changes without adjusting its output volume", 2.1.0)와 `--volume-normalization off`. 계정의 재생 설정에 크로스페이드나 오토믹스가 켜져 있으면 곡이 넘어가는 구간은 섞인 소리(그대로가 아님). `--exclusive`(형식 변환 건너뛰기)는 PipeWire에서만이라 여기서는 못 씀.
- **저장하지 않고 확인하는 법.** 받은 샘플에 2^23을 곱한 값이 정수인지를 메모리에서 세기만 함(곡의 내용은 어디에도 남기지 않음). 음량 조절, 평준화, 리샘플 중 하나라도 거치면 정수가 아니게 됨. 여기에 Soloist가 직접 알려 주는 `audio_quality`(등급, 원본 비트 수)를 같이 봄. FLAC 파일과 비트를 맞대 본 것은 아니므로 "손대지 않았다는 강한 증거"까지임.
- **앱에서 DAC까지.** Siren의 유선 무손실(W2, 브랜치 `claude/project-thread-fzb2t6`)과 같은 길: USB 출력을 곡의 샘플레이트로 열고(폴드 울트라 + 로듐은 44.1/48/96/192/384kHz를 내줌, 12-24), 실제로 열린 값을 재서 맞을 때만 배지를 붙임. **W2는 아직 실기기에서 들어 본 적이 없음**(`docs/PROGRESS.md`의 [실기기] 목록). 이 폰은 로듐에 비트 퍼펙트 출력을 내주지 않으므로 안드로이드의 믹서를 지나감: 같은 샘플레이트, 시스템 음량 최대, 다른 소리 없음일 때만 값이 그대로일 수 있고 증명할 방법은 PC에서 재는 것뿐.
- **PC와 다른 점(중요).** PC에서는 Soloist가 Windows에 직접 소리를 냈고 Siren은 소리를 만지지 않았음(`SOLOIST_PLAN.md` §2.4의 4). 폰에서는 **소리가 반드시 우리 코드를 지나감**(안드로이드에 PulseAudio가 없으므로). 그래서 EQ, 페이드, 유선 무손실을 Siren이 할 수 있게 되지만, 그 자리는 녹음 도구가 쓰는 자리와 같음. 지킬 것: 메모리에서 출력으로만 보내고 파일, 로그, 리포트, 링크 어디에도 쓰지 않음. 디버그용 저장 기능도 만들지 않음.
- **Spotify 앱을 재생기로 쓰는 것(12-22 검토)과 비교.** 그쪽은 소리가 Spotify 앱의 것이라 출력을 어떻게 열지 Siren이 정할 수 없음(유선에서는 보통 48kHz로 바뀐다고 알려짐, 커뮤니티 글). Soloist는 소리가 Siren의 출력으로 나가므로 44.1kHz로 열어 달라고 할 수 있음. 로듐을 쓰는 이 사용자에게는 이것이 실제 차이.

## 6. 약관 (폰에서 달라지는 것만)

12-26에 다시 읽은 원문: Soloist 문서(첫 쪽, 개요, 소리 출력, 인증, 시작하기, 명령줄, 내려받기, 변경 기록), Developer Terms("Last Updated: December 8, 2026"), Developer Policy("Effective as of 7 January, 2027"). Spotify 일반 이용 약관은 여전히 못 읽음(작업 환경이 `www.spotify.com`을 막음).

| 질문 | 답 | 근거 |
|---|---|---|
| 안드로이드에서 쓰면 안 된다는 문장이 있나 | **없음** | 문서는 "available for Linux, Apple Silicon Mac, and x86_64 Windows devices"라고 지원 범위만 말함. 약관의 Approved Devices는 "desktop computers, laptops, netbook PCs, tablets, mobile, and other similar devices" |
| 지원되나 | **아님** | 시작하기의 조건이 "A supported device". 안 돼도 Spotify가 고쳐 줄 일이 없고 막아도 할 말이 없음 |
| 파일을 고치는 것인가 | **아님(내 읽기)** | 금지는 "modifying, editing, altering … disassembling, decompiling, reverse-engineering … the Spotify Platform". Soloist 파일은 받은 그대로이고 뜯어보지 않음. 바꾸는 것은 그 주변(우리 실행기, glibc, 소리 대역 라이브러리). Spotify가 이것을 어떻게 볼지는 모름 |
| 크래시 리포터 | **막지 않음** | 약관 "Monitoring Usage … You agree not to block or interfere with such efforts". Square는 띄우지 않지만 우리는 Soloist가 띄우려는 대로 둠 |
| 소리를 앱이 넘겨받는 것 | **재생만이면 금지 문장 없음, 가장 조심할 곳** | 약관이 금지하는 것은 "facilitating “stream ripping” or other functionalities that make it easier for users to capture or otherwise make permanent copies". 우리는 저장 기능을 만들지 않음(§5) |
| Spotify가 알 수 있나 | **알 수 있다고 봐야 함** | 키는 로그인 때 Spotify로 감("Soloist sends it during Spotify Connect login to prove that the device is allowed"). 크래시 리포트와 기기 정보로 안드로이드인 것이 보일 수 있음. 막히거나 키가 끊길 수 있고, 계정에 무슨 일이 생길지는 모름 |
| 개발 도구에 주면 안 되는 것 | 곡 정보 | 약관 IV: AI 개발 도구에는 Spotify의 문서와 API만. 그래서 시험 앱의 보고서에 곡 이름, 계정 이름을 넣지 않음 |

PC에서 지키는 것(`SOLOIST_PLAN.md` §2.4: 파일을 넣지 않음, 키를 넣거나 보관하지 않음, 받은 그대로, 인증과 90일 만료를 돌아가지 않음)은 폰에서도 그대로. 4번("소리를 캡처, 분석, 저장하지 않음")은 폰에서 "저장하지 않음, 재생에 필요한 만큼만 다룸"으로 바뀜: Siren에 넣게 되면 CLAUDE.md에 그렇게 적고 사용자에게 한 줄로 알림.

## 7. 크기, 메모리, 배터리, 백그라운드, 90일

- **APK**: glibc 파일들 약 3MB(Square의 것을 더한 값 2.96MB) + 우리 실행기와 대역 라이브러리(수십 KB).
- **받는 것**: Soloist 약 13MB(Square의 안내문에 적힌 값. 풀린 크기는 모름).
- **저장 공간**: 재생 캐시. 무손실 한 곡이 25~35MB(Square의 주석). 한도는 없음(기본)이나 100MB 이상으로만 정할 수 있음(문서). 시험 앱은 300MB.
- **메모리, CPU, 배터리**: 아는 값이 없음. Square는 자기 설명에 "librespot … uses less"라고만 적음. 시험 앱이 Soloist 프로세스의 메모리와 CPU 시간을 재서 보고서에 적음(6단계).
- **백그라운드**: 재생 중에는 미디어 포그라운드 서비스 + 웨이크 락. 자식 프로세스는 앱과 운명을 같이함(앱이 죽으면 같이 죽고, 다시 켜질 때 남은 것이 있으면 정리). 화면을 끄고 20분을 시험(6단계).
- **90일**: 빌드 날짜 + 90일이 지나면 종료 코드 10. Spotify는 새 빌드를 자주 올림(Square의 기록: 12-17부터 12-21 사이에만 내용이 다른 빌드가 넷). PC와 같이 **사용자가 누를 때만** 새로 받고, 남은 날을 보여 줌. 새 빌드가 우리 방식과 안 맞을 수 있으므로(Square는 2.0.0에서 겪음), 받기 전 것을 남겨 두고 새 것이 안 뜨면 되돌림.
- **Wi-Fi**: 첫 페어링은 Spotify 앱과 같은 네트워크여야 함. 그 뒤 모바일 데이터에서도 되는지는 시험(6단계).

## 8. 보안

- **Spotify의 프로그램이 앱의 권한으로 돎.** 소스를 볼 수 없는 파일이 앱의 자식 프로세스가 되므로 그 앱의 비공개 파일을 읽을 수 있음. 시험 앱은 다른 것이 없는 별도 앱이라 문제가 없음. **Siren에 넣을 때는** Siren의 쿠키, 서버 비밀번호 파일과 같은 샌드박스에 들어오게 됨: 별도 도우미 앱(자기 샌드박스)으로 떼는 안을 §12에 둠.
- **받은 파일의 진위.** 리눅스 빌드에는 Windows의 서명 같은 것이 없고, 문서의 내려받기 쪽에 체크섬도 없음. 기댈 것은 https와 호스트 하나(`soloist-builds.spotifycdn.com`)뿐. 다른 곳으로 넘기면 버림. 크기 상한, 압축 안의 경로 검사, 일반 파일만 꺼냄(`soloist`, `CHANGELOG.md`, 라이선스 글. 링크는 거부).
- **조종 소켓.** 인증이 없음(Spotify 문서). `127.0.0.1`의 임의 포트로만 열고, 포트를 로그와 보고서에 쓰지 않음. 그래도 같은 폰의 다른 앱이 포트를 찾으면 재생을 조종하고 지금 곡을 읽을 수 있음(PC와 같은 한계).
- **키.** 가린 입력칸 → `soloist setup-api-key`의 표준 입력으로 한 번 → 메모리에서 지움. 앱은 보관하지 않음. 명령줄 인자(`-k`)로 주지 않음. 키는 Soloist가 자기 data 폴더(앱의 비공개 저장소)에 둠. 백업 대상이 아님(`allowBackup=false`). 로그, 보고서, 저장소, CI에 없음.
- **평문 통신은 폰 안에서만.** 시험 앱이 밖으로 보내는 요청은 Spotify의 파일 받기(https) 하나. Soloist의 조종 소켓은 암호화가 없는 `ws://`뿐이라(PC와 같음) `127.0.0.1`로만 붙음: `network_security_config`는 평문 금지 그대로 두고, 주소가 루프백인지 확인하는 손으로 쓴 소켓 코드로 붙음. Square는 Android 16에서 이 연결이 막혀 설정에 `127.0.0.1` 예외를 넣었음(커밋 `b430f9c`). **Siren에 넣게 되면 "평문 통신 금지"의 예외(폰 안 루프백만)로 CLAUDE.md에 적어야 하므로 사용자의 결정이 필요함**(§12). Soloist 자신의 통신은 Soloist가 함.

## 9. 넣어야 하는 것과 라이선스

Siren에 새 라이브러리를 넣으려면 사용자의 승인이 필요함. **시험 앱은 Siren이 아니지만** 같은 것이 나중에 Siren에 들어가게 되므로 여기 모두 적음.

| 무엇 | 어디서 | 라이선스 | 비고 |
|---|---|---|---|
| glibc 2.41의 실행 파일들: `ld-linux-aarch64.so.1`, `libc.so.6`, `libm.so.6`, 그리고 Soloist가 요구하면 `libpthread.so.0`, `libdl.so.2`, `librt.so.1` | Debian 13(trixie) arm64의 `libc6` 꾸러미. 빌드 때 받아 SHA-256을 확인(저장소에 넣지 않음) | LGPL-2.1-or-later | `libc.so.6`에서 바꾸는 것은 셋: 경로 글자 하나(`/etc/resolv.conf`)를 같은 길이의 다른 경로로, `set_robust_list`를 부르는 명령 두 개를 "없는 호출"이라는 답으로. 바꾼 사실, 바꾸는 스크립트, 소스가 있는 곳을 고지에 적어야 함 |
| `libgcc_s.so.1`, `libatomic.so.1` | 같은 Debian의 `libgcc-s1`, `libatomic1` | GPL-3.0-or-later + GCC Runtime Library Exception | 고치지 않고 넣음 |
| 실행기, 신호 그물, 소리 대역 라이브러리 | 우리가 새로 씀(C) | Siren과 같음 | PulseAudio의 공개 API 이름을 따르지만 PulseAudio의 코드는 쓰지 않음 |
| Soloist | Spotify 서버에서 사용자가 받음 | Spotify의 것 | **넣지 않음** |

앱 쪽에 새 Kotlin 라이브러리는 없음(조종 소켓은 손으로 씀, §8).

## 10. 시험 앱(M0) 지시서 (코드 스레드용)

모델과 노력: Opus, xhigh(소리 출력과 네이티브). 새 브랜치는 `main`에서.

### 10.1 무엇인가

- Siren과 **따로 설치되는** 작은 앱. 이름 "Soloist 시험", 패키지 `io.github.ihaival.siren.soloistprobe`, targetSdk 37, minSdk 34, arm64-v8a만. `allowBackup=false`, 평문 통신 금지.
- 자리: 저장소의 `probes/soloist-phone/` 아래에만. `next/`, `core/`, `ui/`, `wear/`, `desktop/`는 건드리지 않음. 이 브랜치는 `main`이나 테스트 빌드 브랜치에 합치지 않음.
- 화면: 단계마다 단추 하나와 결과 몇 줄, 맨 아래 "보고서 복사". 한국어만(시험 앱이라 세 언어 규칙의 예외로 둠). Material 없음.
- 빌드: 자기 워크플로(`soloist-probe.yml`)가 APK를 만들고, Siren 테스트 빌드와 같은 방법으로 사용자에게 링크를 줌(`.claude/skills/verify`와 메모리 `cloud-ci`). **매번 같은 키로 서명**해 덮어 설치가 되게 함(지우고 다시 깔면 페어링과 키가 사라짐).

### 10.2 하지 않는 것 (어기면 시험 자체를 버림)

1. Soloist 파일을 저장소, CI, 산출물, 캐시에 넣거나 CI에서 받지 않음. 받는 것은 사용자의 폰에서 사용자가 단추를 눌렀을 때뿐. 테스트는 가짜 프로그램으로.
2. Soloist 파일을 고치거나, 디스어셈블하거나, 안의 글자를 뽑지 않음. 쓰는 것은 문서에 있는 명령줄과 WebSocket 명령, 그리고 Soloist와 로더가 스스로 내놓는 출력뿐. 내부 설정 파일을 쓰지 않고 문서에 없는 Spotify 서비스를 부르지 않음.
3. 키: §8대로. 문자열로 오래 들고 있지 않고, 어떤 로그에도 찍지 않음.
4. 소리: 메모리에서 출력으로만. 파일로 쓰는 코드, 디버그 덤프를 만들지 않음.
5. Soloist가 스스로 하는 통신과 크래시 리포터를 막지 않음.
6. Square(GPL)의 코드를 옮기지 않음. 이 문서와 공개 문서(ELF와 auxv, glibc, PulseAudio API, Android)로 새로 씀. BitChord, Echo도 같음.
7. 보고서에 넣지 않는 것: 키, 계정 이름, 곡과 앨범 이름, URI, IP 주소, Wi-Fi 이름, 포트 번호, Soloist의 로그 원문(아래에 적은 줄만 예외).

### 10.3 네이티브 부분 (모두 새로 씀)

**(가) 실행기** `libsoloistrun.so`: libc가 없는 정적 실행 파일(고침: bionic용이 아님), 네이티브 라이브러리 폴더에서 실행됨. 안드로이드의 링커가 이 프로세스에서 아예 돌지 않으므로 `LD_` 변수를 볼 일이 없고, 같은 파일이 리눅스에서도 돌아 클라우드에서 시험할 수 있음.
- 하는 일: 프로그램 파일을 메모리에 올리고(PT_LOAD), glibc 로더를 올리고, 커널이 하듯 스택(인자, 환경, auxv)을 만들고, 로더의 시작점으로 넘어감.
- 올리는 방법 둘을 다 만들고 차례로 시도, 어느 것이 됐는지 한 줄로 알림: ① 데이터 폴더의 파일에서 바로(파일은 읽기 전용으로) ② 메모리 파일로 옮겨 가진 디스크립터에서. 메모리 파일을 경로(`/proc/self/fd/N`)로 다시 열지 않음(Android 17이 막음). ①이 되면 그쪽을 씀: 파일에서 필요한 만큼만 읽혀 메모리가 덜 듦(②는 파일 전체가 메모리에 있음).
- 넘어가기 전에: SIGSYS 처리기를 깔고, 나머지 신호는 기본값으로, 막힌 신호 없음.
- SIGSYS 처리기: libc를 부르지 않는 코드(직접 시스템 호출만, 스택 보호 없음). 막힌 호출이 `accept`면 `accept4(…, 0)`를 대신 불러 결과를 돌려주고, 그 밖에는 `-ENOSYS`. 호출 번호마다 처음 한 번 표준 오류에 한 줄.
- 이 그물의 한계: **신호가 막힌 동안 막힌 호출이 나오면 처리기가 못 돌고 프로세스가 죽음.** glibc는 스레드를 만드는 동안과 fork한 자식의 첫머리에서 모든 신호를 막음(직접 시스템 호출이라 (나)가 못 말림). 그 구간에 나오는 것이 `clone3`(Android 14부터 허용), `rseq`(아래 환경 변수로 끔), 그리고 `set_robust_list`. 고침(12-26): 마지막 것은 매번 불리므로 glibc의 그 두 자리를 고침(아래 "glibc"). 고치지 않은 glibc는 첫 스레드에서 SIGSYS로 죽는 것을 확인함.
- glibc용 환경 변수(`LD_LIBRARY_PATH`, `LD_PRELOAD`, `GLIBC_TUNABLES=glibc.pthread.rseq=0`, `SSL_CERT_FILE` 등)는 실행기가 **새 스택에만** 넣음. 실행기 자신을 띄우는 안드로이드 링커가 보면 안 됨.
- Soloist는 도우미(크래시 리포터)를 띄울 때 `/proc/self/exe`를 다시 실행하는데 그것은 이 실행기임. 그때도 같은 방식으로 Soloist가 뜨게 함(필요한 값을 우리만의 이름으로 환경에 남겨 둠). 그 실행에서 안드로이드 링커가 glibc용 `LD_` 변수를 보면 실패하므로, 아래 (나)가 glibc가 읽은 뒤 환경에서 지움.
- 같은 소스가 리눅스 aarch64용 정적 실행 파일로도 빌드되게 써서, 클라우드에서 `qemu-aarch64`로 "올리고 넘어가기"를 미리 확인함(샌드박스는 흉내 못 냄).

**(나) 지킴이** `libsoloistguard.so`: glibc용, `LD_PRELOAD`.
- 주소 조회: `getifaddrs`를 소켓 `ioctl`로 대신함(glibc의 것은 앱에 막힌 netlink를 씀). 실제 앱에서 Soloist가 이것으로 자기 주소를 찾는지는 폰에서 봄.
- `sigaction`, `signal`이 SIGSYS 처리기를 바꾸지 못하게, `sigprocmask`, `pthread_sigmask`가 SIGSYS를 막지 못하게 함(처리기가 바뀌거나 막히면 막힌 호출 하나에 프로세스가 죽음).
- 시작할 때 환경에서 `LD_PRELOAD`, `LD_LIBRARY_PATH`를 지움(위 이유).

**(다) 소리 대역** `libpulse.so.0`: glibc용. PulseAudio의 클라이언트 API 가운데 Soloist가 찾는 것만.
- 예상 범위(Square의 대역이 내놓는 이름들, 모두 PulseAudio의 공개 API): `pa_threaded_mainloop_{new,start,stop,free,lock,unlock,signal,wait,get_api}`, `pa_context_{new,set_state_callback,connect,disconnect,get_state,errno,unref,set_subscribe_callback,subscribe,get_sink_input_info,set_sink_input_volume}`, `pa_stream_{new,new_with_proplist,set_state_callback,set_started_callback,set_underflow_callback,get_state,get_index,is_corked,connect_playback,disconnect,unref,writable_size,write,cork,flush,update_timing_info,get_timing_info}`, `pa_proplist_{new,free,sets}`, `pa_operation_{get_state,unref}`, `pa_cvolume_{avg,set}`, `pa_strerror`, `pa_gettimeofday`, `pa_timeval_diff`, `pa_usec_to_bytes`. 쓰이지 않더라도 `pa_stream_set_write_callback`, `pa_stream_get_latency`, `pa_stream_drain`, `pa_stream_trigger`는 같이 둠.
- 실제 범위는 폰에서 확인: 2단계에 "찾는 이름 보기"를 두어 glibc 로더의 진단(`LD_DEBUG=symbols`)에서 `pa_`, `pw_`로 시작하는 이름만 골라 보고서에 적음. 없는 이름이 나오면 다음 빌드에서 채움.
- 받은 PCM은 앱이 만든 FIFO로 보냄(형식 알림, 소리, 멈춤, 이어 하기, 비우기). 앱이 읽는 속도가 곧 재생 속도(앱의 출력이 밀리면 여기 버퍼가 차고 `writable_size`가 줄어듦). 타이밍 정보는 실제로 넘긴 양으로 답함. 받은 것을 버리지 않음.
- 호출마다 횟수를 세어 두었다가 스트림이 끝날 때 표준 오류에 한 줄씩(이름과 횟수만).

**(라) 시험용 프로그램** `libsoloistcheck.so`: glibc용 작은 실행 파일(우리 것). 1단계에서 Soloist 대신 돌림: 스레드 4개 만들기, `getaddrinfo`, `127.0.0.1`에서 `accept`, `dlopen("libpulse.so.0")` 뒤 1초짜리 440Hz 음을 Soloist가 할 법한 순서로 내보내기, 자기 자신을 `/proc/self/exe`로 한 번 더 실행하기. 각 줄에 `ok`나 오류 번호.

**glibc**: Debian trixie arm64 `libc6`(Spotify가 시험한다는 2.41)에서 필요한 파일만. 빌드 스크립트(`glibc/prepare.py`)가 주소와 SHA-256을 고정해 받고(`packages.json`), `libc.so.6`에서 정확히 세 곳만 바꿈: ① `/etc/resolv.conf`를 같은 길이의 `/proc/self/cwd/r`로 ② ③ `set_robust_list`를 부르는 `svc` 명령 둘을 "없는 호출"(-38)이라는 답으로. 찾은 수가 한 번, 두 번이 아니면 멈춤. 고침(12-26): 처음에는 "그 밖의 바이트는 건드리지 않음"이라고 적었으나 ② ③이 필요함. APK에는 `lib….so` 이름으로 넣고(`useLegacyPackaging`), 데이터 폴더에 glibc가 찾는 이름의 링크를 만듦(링크가 안 되면 복사).

### 10.4 앱 부분과 단계

보고서 첫머리(0단계, 단추 없음): 기기 모델, Android와 One UI 버전, 커널 버전, 페이지 크기, 이 앱의 SELinux 도메인(`/proc/self/attr/current`의 앞부분), targetSdk, 시험 앱 버전.

| 단계 | 단추 | 하는 일 | 보고서에 적는 것 |
|---|---|---|---|
| 1 | 샌드박스 확인 | (라)를 실행기로 돌림. 올리는 방법 ①, ②를 각각. 1초 음이 폰에서 들려야 함 | 방법별 성공/실패와 오류, 걸린 호출 번호들, (라)의 각 줄, 받은 소리의 형식과 길이 |
| 2 | Soloist 받기 | `https://soloist-builds.spotifycdn.com/soloist_release_arm64.tar.gz` 하나만, 다른 호스트로 넘기면 중단, 300MB 상한. 일반 파일만 꺼냄(`soloist`, `CHANGELOG.md`, 라이선스 글). 이어서 `soloist --version`과 "찾는 이름 보기" | 파일 크기와 SHA-256, `--version` 출력(버전, 빌드 시각), 남은 날, 찾는 이름 목록, 종료 코드나 죽은 신호 |
| 3 | 키 넣기 | 가린 입력칸 → `soloist setup-api-key --data-dir …`의 표준 입력 | "저장됨"이나 종료 코드만 |
| 4 | 기기로 켜기 | 포그라운드 서비스(mediaPlayback)에서 `soloist -n "Siren Test" -D … -C … -z 300 -w 127.0.0.1:0 --volume-passthrough --volume-normalization off -v`. 로컬 네트워크 권한을 받음. 상세 로그에서 ZeroConf의 포트와 경로가 나오면 NsdManager로 `_spotify-connect._tcp`를 알림(TXT: `CPath`, `VERSION=1.0`, `Stack=SP`). data 폴더의 `ws.port`로 소켓에 붙음 | 켜짐/종료 코드, ZeroConf 줄이 있었는지(포트는 빼고), 알림 등록 결과, `ws.port`가 생겼는지, `auth_state.logged_in`, 로그 중 "discovery", "zeroconf", "expire"가 든 줄(숫자와 경로는 가림) |
| 5 | (재생은 Spotify 앱에서) | 소리를 FIFO에서 읽어 `AudioTrack`(부동소수점, 받은 샘플레이트)으로. 화면에 소켓이 알려 주는 만큼(곡 제목, 아티스트, 있으면 커버)과 "Spotify"를 보임(정책: 재생 중 표시) | 스트림 형식(샘플레이트, 채널, 샘플 형식), `audio_quality`의 등급과 비트 수, 24비트 격자에 맞는 샘플의 비율과 16비트 격자 비율, 끊긴 횟수, (다)의 호출 횟수 |
| 6 | 재기 시작/끝 | Soloist 프로세스의 메모리(VmRSS)와 CPU 시간을 10초마다, 화면 켜짐 여부, 네트워크 종류 | 분당 CPU 초, 메모리 최소/최대, 잰 시간, 그동안 프로세스가 죽었는지와 종료 이유 |
| 그 밖 | 끄기 / 모두 지우기 | 끄기: SIGTERM, 안 죽으면 SIGKILL. 지우기: data, cache, 받은 파일 | — |

- USB DAC이 꽂혀 있으면 5단계 보고서에 한 줄 더: 출력을 44.1kHz로 청했을 때 안드로이드가 실제로 연 값(W2가 재는 방법: 시작하지 않은 AAudio 스트림의 `getHardwareSampleRate/Format`). 여유가 없으면 빼도 됨. 유선 무손실 자체는 W2의 실기기 확인이 답할 일.
- 앱을 켤 때 data 폴더의 `soloist.pid`가 가리키는 프로세스가 살아 있고 우리 것이면 정리.
- 네트워크가 없을 때 켠 Soloist는 스스로 다시 로그인하지 않는다고 함(Square). 시험 앱은 다시 켜는 단추만 둠.

### 10.5 클라우드에서 확인할 것과 못 하는 것

CI의 `soloist-probe.yml`이 푸시마다 셋을 돌림. 어느 것도 Soloist를 받지 않고, 그 자리에 우리가 쓴 가짜(`native/test/fake_soloist.c`)를 씀.

- **진짜 64비트 ARM 기계 + Android 17의 시스템 호출 필터**(Google의 이미지에서 꺼낸 허용 번호): 실행기, glibc, 지킴이, 소리 대역, 시험용 프로그램, 가짜 Soloist의 버전·키·두 곡·끄기.
- **Android 17 에뮬레이터(x86_64)**: 앱의 여섯 단계를 화면의 단추로 처음부터 끝까지, 화면을 끄고 재생, 앱이 죽었다 다시 켜진 뒤. SELinux와 시스템 호출 필터는 진짜.
- **단위 시험**: 압축 풀기와 경로 검사, 받기 규칙(가짜 서버), 보고서에 들어가면 안 되는 것, 조종 소켓, 샘플 세기.
- **결과(12-26, 빌드 b7 = `2635c84`)**: 셋 다 통과. 에뮬레이터에서 진짜 앱 샌드박스 안의 리눅스 프로그램이 파일에서도 메모리에서도 뜨고, `Siren Test`가 다른 기기에 보이고 닿으며, 화면을 끈 채 소리가 그대로(24비트 격자 100%, 끊김 0번) 나옴. Soloist 대신 가짜로 본 것이고 에뮬레이터는 x86_64라, ARM 폰에서의 첫 실행은 아님. x86의 glibc만 쓰는 옛 시스템 호출(`mkdir` `poll` `epoll_wait` 따위)은 실행기가 새 호출로 바꿔 줌: ARM에는 없는 호출이라 폰과는 상관없음.
- **못 하는 것**: 진짜 Soloist(키가 없고, 받지 않기로 했음), 삼성 폰의 규칙, 진짜 Spotify 앱과의 페어링, 귀로 듣는 소리, 배터리. **첫 실제 실행은 사용자의 폰**.

### 10.6 통과 기준

1. **뜸**: 2단계에서 `soloist --version`이 버전을 찍음.
2. **재생됨**: 페어링되고, 한 곡이 끝까지 나오고 다음 곡으로 넘어감. `audio_quality` 등급이 `lossless`.
3. **그대로임**: 44,100Hz 부동소수점 스트림에서 격자에 맞는 샘플이 99.9% 이상(곡 사이 구간 제외).
4. **버팀**: 화면을 끄고 20분 동안 끊김과 죽음이 없음.

**첫 실기기 결과(12-26 저녁, 폴드 울트라, One UI 9 / Android 17, 빌드 b7, Soloist 2.1.1.16):**

| 기준 | 결과 |
|---|---|
| 1 뜸 | 통과. 샌드박스 확인도 파일과 메모리 둘 다 모두 됨. 막힌 시스템 호출은 99와 202뿐(예상한 둘) |
| 2 재생됨 | 통과. 페어링, 끝까지 나오고 넘어간 곡 3개, 등급 lossless(16비트와 24비트 곡) |
| 3 그대로임 | 통과. 16비트 곡은 16비트 격자 100.000%(235초), 24비트 곡은 24비트 격자 100.000%(938초). **앱에 닿을 때까지**의 이야기이고, 스피커로 나가는 길은 안드로이드의 믹서를 지남 |
| 4 버팀 | **일부만**. 20.3분을 쟀지만 화면이 꺼진 것은 13.2분이고 충전 중이었음(충전 중에는 안드로이드의 절전이 걸리지 않음). 그동안 받는 쪽 끊김 0번, 죽음 없음 |

그 밖에 보고서에서 읽은 것:

- 출력 쪽 끊김 2번(전체 시간). 재기의 "끊김"은 받는 쪽만 세어서, 이 2번이 20분 안이었는지 곡을 건너뛸 때였는지 모름. 우리 출력 버퍼는 0.2초로 짧음.
- 시작한 곡 12개 중 9개는 끝까지로 세지 않음. 소리가 모두 20.2분이라 건너뛴 곡이 많았던 것으로 보이지만, 확인한 것은 아님.
- 조종 오류 1번: 번호만 세고 종류는 적지 않아 원인 모름.
- Soloist가 재생 시각을 초당 76번쯤 물음. 프로세서는 분당 3.32초(한 코어의 5.5%), 시험 앱은 0.96초. 메모리 11~51MB.
- 아직 모르는 것: 배터리, 충전기를 뺀 긴 재생, 모바일 데이터, 로듐, 폰을 껐다 켠 뒤, 페어링을 같은 폰의 Spotify 앱에서 했는지, PC의 Soloist가 끊겼는지.

**두 번째 결과(12-26 20:52 KST에 받음, 같은 폰과 빌드, 충전기를 뺌):**

| 기준 | 결과 |
|---|---|
| 4 버팀 | **통과.** 20.3분을 쟀고 그중 화면이 꺼진 것이 19.7분, 충전기 없이 Wi-Fi. 받는 쪽 끊김 0번, 죽음 없음 |

- 배터리 58% → 56%(스피커로 20분). 1% 단위라 거친 값: "20분에 2%쯤"까지만 말할 수 있음.
- Soloist 메모리 19~45MB, 프로세서 분당 4.46초(한 코어의 7.4%), 시험 앱 분당 0.98초.
- 지금까지 받은 소리 2484초에 출력 쪽 끊김은 여전히 2번: 첫 보고서의 그 2번이고 이 20분에는 하나도 늘지 않음.
- 등급에 `very_high`도 나옴: 무손실이 없는 곡은 그렇게 옴(PC와 같음). 24비트 곡 2207초, 16비트 곡 235초가 모두 격자 100.000%.
- 시작한 곡 22개, 끝까지 나오고 넘어간 곡 10개. 조종 오류는 여전히 1번(종류 모름).
- 여전히 모르는 것: 모바일 데이터, 로듐, 폰을 껐다 켠 뒤, 페어링을 같은 폰의 Spotify 앱에서 했는지, 한 키로 폰과 PC가 같이 되는지, 더 긴 시간의 배터리.

1이 안 되면 폰에서는 접음(사용자에게 그대로 알림). 1은 되는데 2나 3이 안 되면 원인을 보고 한두 번 더.

### 10.7 만들면서 정한 것 (12-26, 코드 스레드)

- 명령줄에 `-i 100`을 더함: 처음 음량(기본 40)이 앱의 출력을 줄여 "그대로"를 볼 수 없게 하지 않도록. Spotify 앱의 음량 막대는 앱의 출력 크기로 받음.
- 격자 비율은 등급마다 따로 세고, 등급이 바뀐 뒤 5초는 어느 쪽에도 넣지 않음. 곡 사이가 섞이는 경우를 가려 보려고 "온전한 초"(1초 안의 샘플 99.9% 이상이 격자 위)도 같이 적음.
- 커버 그림은 Spotify의 그림 서버(`*.scdn.co`, `*.spotifycdn.com`)에서만 받아 메모리에만 둠. 그래서 앱이 스스로 밖으로 보내는 요청은 Soloist 받기와 이것 둘.
- 보고서에는 단계마다 정한 줄만 들어가고, 복사하기 전에 화면에 나왔던 이름과 주소 모양을 한 번 더 찾아 가림.
- APK는 이 브랜치의 `probes/soloist-phone/out/`에 CI가 올림(이 브랜치는 어디에도 합치지 않음). Siren의 테스트 빌드 목록에는 넣지 않음.

## 11. 사용자에게 부탁할 확인 [실기기: 폴드 울트라]

빌드가 나오면 이 순서로. 단계마다 끝에 "보고서 복사"를 눌러 붙여 주면 됨.

1. 설치하고 "샌드박스 확인"을 누름. 짧은 삐 소리가 나는지.
2. "Soloist 받기"(Wi-Fi 권장, 약 13MB).
3. Spotify 개발자 사이트에서 만든 자기 Soloist 키를 넣음(PC에서 쓰는 것과 같은 키. 한 키로 기기 둘이 되는지는 문서에 없음: 안 되면 PC 것이 끊길 수 있음).
4. "기기로 켜기" 뒤, 같은 폰의 Spotify 앱 → 기기 목록 → "Siren Test"를 고름. 목록에 없으면 같은 Wi-Fi의 탭 S10+나 PC의 Spotify 앱에서(처음 한 번만 필요).
5. Spotify 앱의 기기 목록에서 "Siren Test" 옆 `>` → 오디오 품질 → 무손실. 다음 곡부터 적용됨.
6. 한 곡을 끝까지 듣고 다음 곡으로 넘어가는 것까지.
7. "재기 시작"을 누르고 화면을 끈 채 20분 재생, 다시 켜서 "재기 끝".
8. 되면 더: 모바일 데이터에서, 로듐을 꽂고, 폰을 껐다 켠 뒤.

## 12. 시험이 통과하면 정할 것

**12-26 밤에 정해진 것** (자세한 것은 `docs/SOLOIST_PHONE_SIREN_PLAN.md` §2):

- 1번: 넣음. 사용자 "ㅇㅇ"(12-26 20:16 KST, 코디네이터의 "PC처럼 본인 Soloist 키를 넣은 사람만 쓰는 선택 기능으로 하고, 처음엔 꺼 두는 걸 추천해요. Siren에 넣기 시작할까요?"에).
- 2번과 3번: **Siren 안에 넣음.** 사용자 카드 12-26 20:19 KST "Siren 안에 넣기"(같이 물은 "도우미 앱으로 따로", "넣지 않기"는 고르지 않음). 테스트 빌드부터. 정식 빌드에 넣을지는 아직 묻지 않음.
- 4번: Android 14 이상에서만으로 시작(계획 스레드가 정함. 사용자의 기기는 모두 해당).

아래는 물었던 글 그대로 남김.

1. Siren에 넣을지. 넣는다면 PC의 Soloist처럼 기본은 꺼짐, "누르면 받기".
2. Siren 안에 넣을지, **별도 도우미 앱**으로 뗄지. 도우미 앱이면 Spotify의 프로그램이 Siren의 파일을 볼 수 없고 Siren의 APK가 그대로이며 정식 빌드에서 빼기도 쉬움. 대신 앱을 하나 더 깔아야 함.
3. §9의 라이브러리 승인(glibc, libgcc, libatomic)과 보안 규칙의 예외 둘: 폰 안 루프백 소켓의 평문(§8), 내려받은 Spotify의 프로그램을 실행하는 것.
4. Android 14 이상에서만으로 시작할지(12, 13은 glibc를 더 고쳐야 함).
5. 만들 것(참고): 코어의 소리 엔진이 Soloist의 PCM을 받는 입구(유선 무손실, 페이드가 여기 붙음), PC에서 만든 조종 코드(Web API로 목록 보내기 + 소켓)를 폰으로, 설정 화면(`SOLOIST_SCREENS.md`의 네 단계), 새 빌드가 안 맞을 때 되돌리기.

## 13. 출처

12-26에 읽음.

- `https://github.com/Lelonio/Square` @ `d4a6243`(12-24): `README.md`, `soloist/README.md`, `soloist/{launch,seccomp,pulse}/`, `app/…/playback/soloist/`, `app/…/playback/HiFi.kt`, `scripts/soloist/`, 커밋 `fa0666d` `1649147` `1e8b571` `8e847e2` `31adebf` `dd0fa44` `0e99815` `b430f9c`, "Soloist"가 든 이슈 18개의 제목과 #261 #318 #347 #371의 본문. 방식만 참고, 코드는 가져오지 않음
- `https://github.com/SirioNero/MusicAssistantServer-on_Android/pull/8` (요약 도구로 읽음)
- `https://developer.spotify.com/personal/documentation/soloist`와 그 아래 `concepts/{overview,audio-output}`, `tutorials/getting-started`, `concepts/authentication`, `features`, `howtos/basic-integration`, `reference/{command-line,downloads-and-updates,changelog}` (원문), `https://developer.spotify.com/terms`, `https://developer.spotify.com/policy` (원문)
- Android 17 정책: `https://github.com/LineageOS/android_system_sepolicy` `lineage-24.2`의 `private/{seapp_contexts,untrusted_app.te,untrusted_app_34.te,untrusted_app_all.te,app_neverallows.te,domain.te}`, `public/te_macros`. 시스템 호출 목록: `https://github.com/LineageOS/android_bionic`의 `libc/SECCOMP_ALLOWLIST_{APP,COMMON}.TXT`, `SYSCALLS.TXT`(`lineage-19.1`부터 `24.2`까지 비교)
- 자식 프로세스 제한: `https://github.com/LineageOS/android_frameworks_base` `lineage-24.2`의 `services/core/java/com/android/server/am/{PhantomProcessList,ActivityManagerConstants,ActivityManagerService}.java`. 로컬 네트워크 권한: Android 개발자 문서(검색 발췌로만 봄)
- 못 읽은 것: `source.android.com`, `www.spotify.com`(작업 환경이 막음), 삼성의 정책

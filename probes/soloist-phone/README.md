# Soloist 시험 (Siren이 아님)

Spotify의 리눅스용 Soloist가 루팅하지 않은 안드로이드 폰에서 도는지만 보는 작은 앱입니다. 계획과 규칙은 `docs/SOLOIST_PHONE_PLAN.md`(특히 10.2 "하지 않는 것").
Siren의 빌드는 이 폴더를 모르고, 이 브랜치는 어디에도 합치지 않습니다.

| 자리 | 무엇 |
|---|---|
| `native/launch.c` | 실행기: 받은 리눅스 프로그램을 메모리에 올리고 glibc의 로더로 넘어감 |
| `native/guard.c` | 지킴이: 앱 샌드박스에서 glibc 프로그램이 기대는 몇 가지를 지킴 |
| `native/pulse.c` | 소리 대역(`libpulse.so.0`): 소리를 메모리로 앱에 넘김 |
| `native/check.c` | 1단계에서 Soloist 대신 도는 우리 프로그램 |
| `glibc/` | Debian 13의 glibc를 주소와 SHA-256으로 고정해 받고 세 곳을 고치는 스크립트 |
| `app/` | 앱(Kotlin, 표준 라이브러리만) |
| `native/test/`, `test-on-emulator.sh` | 가짜 Soloist와 시험 |
| `out/` | CI가 올린 APK와 에뮬레이터 화면 |

저장소, CI, APK 어디에도 Soloist 파일은 없습니다. 앱은 사용자가 단추를 눌렀을 때만 Spotify의 주소에서 받습니다.

```
probes/soloist-phone/native/make.sh arm64      # 네이티브와 glibc (x86_64는 에뮬레이터용)
./gradlew -p probes/soloist-phone :app:testDebugUnitTest :app:assembleRelease
python3 probes/soloist-phone/native/test/whole.py arm64 LIBS   # 64비트 ARM 리눅스에서
```

들어 있는 남의 것: glibc 2.41(LGPL-2.1 이상, 고친 곳은 앱의 "들어 있는 것과 라이선스"에), libgcc와 libatomic(GPL-3.0 + GCC Runtime Library Exception).

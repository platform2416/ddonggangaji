# 🐶 똥강아지 — 말로 거는 전화 앱

어르신이 연락처를 찾거나 단축번호를 외우지 않아도, **큰 버튼 하나를 누르고 말한 뒤 손을 떼면** 바로 전화가 걸리는 안드로이드 앱입니다.

- 앱 이름: 똥강아지
- 패키지: `com.ddonggangaji.voicecall`
- 지원: 안드로이드 7.0(API 24) 이상, targetSdk 35
- 언어: 한국어 UI / 한국어 음성 인식 / 한국어 음성 안내(TTS)

## 이렇게 동작해요

1. 화면 한가운데의 큰 파란 버튼을 **누른 채로** 말합니다.
   (버튼이 초록색으로 바뀌고 "듣고 있어요..." 라고 알려 줍니다.)
2. 말이 끝나면 **손을 뗍니다.** 그 순간 듣기를 마치고 무슨 말인지 알아냅니다.
3. 연락처에 있는 이름이면 → "아들 에게 전화를 걸게요" 안내 후 바로 전화를 겁니다.
4. 연락처에 없거나 "근처 약국", "주변 식당" 처럼 말하면 → 현재 위치에서 가장 가까운 가게의 전화번호를 찾아 연결합니다.
5. 같은 이름이 여러 명이면 큰 버튼 2~3개로 보여 주고, 음성으로도 알려 줍니다.

말할 수 있는 예:

- "아들한테 전화해" · "딸 전화 걸어줘" · "김철수" · "엄마한테 전화 걸어 주세요"
- "근처 약국" · "주변 식당" · "가까운 김밥천국 연결해줘"

## 폴더 구조

```
apps/ddonggangaji/
├── .github/workflows/android-build.yml   # GitHub Actions 자동 빌드 (APK + AAB)
├── build.gradle.kts                      # 프로젝트 설정
├── settings.gradle.kts
├── gradle.properties
├── gradle/wrapper/                       # Gradle 8.13 래퍼 (gradlew 포함)
├── local.properties.example              # 카카오 키 넣는 곳 (예시)
├── PRIVACY_POLICY.md                     # 플레이 스토어 등록용 개인정보처리방침 초안
├── PLAY_STORE_LISTING.md                 # 스토어 등록 문구·데이터 보안 답변 초안
├── store/icon-512.png                    # 플레이 콘솔에 올릴 앱 아이콘 (512×512)
└── app/
    ├── build.gradle.kts                  # 앱 모듈 설정 (키 주입, 서명)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/ddonggangaji/voicecall/
        │   │   ├── MainActivity.kt              # 큰 버튼 화면 + 전체 흐름
        │   │   ├── SettingsActivity.kt          # 작은 설정 화면 (키 확인/테스트)
        │   │   ├── speech/SpeechRecognizerManager.kt  # 누르고 말하기 음성 인식
        │   │   ├── speech/TtsSpeaker.kt               # 한국어 음성 안내
        │   │   ├── contacts/ContactResolver.kt        # 이름 → 전화번호 찾기
        │   │   ├── places/KakaoLocalClient.kt         # 카카오 키워드 검색 API
        │   │   ├── places/LocationHelper.kt           # 현재 위치 한 번 가져오기
        │   │   ├── places/PlaceFinder.kt              # 위치 + 검색 묶기
        │   │   ├── places/KakaoKeyStore.kt            # 카카오 키 보관
        │   │   └── util/UtteranceParser.kt            # 말에서 이름/가게 뽑기
        │   └── res/                              # 화면, 색, 아이콘, 한국어 문구
        └── test/java/com/ddonggangaji/voicecall/  # 자동 테스트 (10개)
```

## 빌드 방법 (GitHub 사용)

1. GitHub에 새 저장소(Repository)를 만들고 이 폴더(`apps/ddonggangaji`) 안의 파일을 그대로 올립니다.
2. 저장소의 **Settings → Secrets and variables → Actions** 에서 아래를 추가합니다. (모두 선택 사항)
   - `KAKAO_REST_API_KEY` — 카카오 REST API 키 (없어도 빌드됩니다)
   - `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` — 릴리스 서명 키 (있으면 서명된 AAB)
3. `main` 브랜치에 push 하면 **Actions → Android Build** 가 자동으로 돌고, 끝나면 Artifacts 에서
   `ddonggangaji-debug-apk`(폰에 설치용)와 `ddonggangaji-release-aab`(플레이 스토어 업로드용)를 내려받을 수 있습니다.

## 내 PC에서 빌드하기

```bash
cd apps/ddonggangaji
echo "sdk.dir=/안드로이드/SDK/경로" > local.properties   # 안드로이드 스튜디오가 만든 값을 그대로 쓰면 됩니다.
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew bundleRelease        # app/build/outputs/bundle/release/app-release.aab
./gradlew testDebugUnitTest    # 자동 테스트 (이름 뽑기 7개 + 화면 구성 3개)
```

## 카카오 REST API 키 받기 (주변 가게 찾기에 필요)

1. https://developers.kakao.com 접속 → 카카오 계정으로 로그인
2. **내 애플리케이션 → 애플리케이션 추가하기** (앱 이름: 똥강아지)
3. **앱 키** 화면의 **REST API 키**를 복사
4. 키를 넣는 세 가지 방법 중 하나:
   - GitHub Secrets `KAKAO_REST_API_KEY` 에 넣기 (권장)
   - `local.properties` 에 `KAKAO_REST_API_KEY=발급받은키` 한 줄 추가
   - 앱을 켠 뒤 오른쪽 위 작은 설정 아이콘 → 키 붙여넣기 → 저장 (핸드폰에만 저장됨)
5. 키가 없으면 앱은 죽지 않고, "지도에서 찾기" 버튼으로 안내합니다.

## 릴리스 서명 키 만들기 (플레이 스토어 업로드용)

```bash
keytool -genkeypair -v -keystore release.jks -alias ddonggangaji \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 release.jks > release.jks.base64
```

- `release.jks` 와 비밀번호는 **절대 잃어버리면 안 됩니다.** (앱 업데이트 때 같은 키가 필요합니다. 잃어버리면 플레이 콘솔에서 업로드 키 재설정을 요청해야 합니다.)
- GitHub Secrets 에 `RELEASE_KEYSTORE_BASE64`(base64 파일 내용), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` 를 넣으면 빌드가 자동으로 서명합니다.
- 서명 키가 없으면 AAB 는 **서명 없이** 만들어집니다. 플레이 스토어에 올리기 전에는 반드시 서명이 필요합니다.

## 폰에서 바로 테스트하기

디버그 APK 를 폰으로 옮긴 뒤 열면 설치됩니다.
("출처를 알 수 없는 앱 허용"을 한 번 켜야 합니다.) 플레이 스토어에 올리기 전 테스트는 이 방법으로 하면 됩니다.

## 알아 두실 점

- 음성 인식은 핸드폰에 설치된 구글 음성 인식 서비스를 사용합니다. 인터넷이 끊기면 인식이 안 될 수 있습니다.
- 연락처에 저장된 이름 그대로 말하는 것이 가장 잘 맞습니다. ("아들", "엄마" 처럼 저장해 두면 편합니다.)
- 위치 권한을 허용하지 않으면 주변 가게 찾기는 "지도에서 찾기"로 대신 안내합니다.
- 전화 권한(CALL_PHONE)이 없으면 다이얼 화면까지만 열립니다. (사용자가 한 번 더 눌러야 전화가 걸립니다.)

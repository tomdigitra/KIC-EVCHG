# EV 충전기록 (KIC EVCHG)

회사 전기차 충전이 끝나면 충전기 화면을 찍고, 차량을 고르고, 충전량을 확인해
잔디 "전기차 충전 기록" 토픽에 사진과 함께 올리는 안드로이드 앱.

## 사용 순서

1. 앱을 열면 카메라가 바로 뜬다. 이미 찍은 사진을 쓰려면 카메라를 닫고 [앨범]을 누른다.
2. 충전량이 자동으로 채워진다. 틀리면 직접 고친다.
3. 차량을 고른다. (이 폰에서 지난번 올린 차가 미리 선택돼 있다)
4. [잔디에 올리기] → 확인 창에서 [올리기]

- 찍은 사진이 충전완료 화면이 아니면(충전중 등) 경고가 뜨고 [다시 촬영] / [그대로 사용]을 고른다.
- 화면 아래 "최근 올린 기록"에 이 폰에서 올린 최근 3건(일시, 차량, kWh)이 보인다.
- 오른쪽 위 톱니(설정), 전원(앱 닫기) 아이콘. 모든 항목이 스크롤 없이 한 화면에 보인다.
- 사진은 충전기 디스플레이 부분만 자동으로 잘라 확대해서 올린다. 화면 영역을 못 찾으면 사진 전체를 올린다.

디자인: ITAD 홈페이지 색(네이비 #1F2B3A, 민트 #49D98D) 기반 A안. 색은 `res/values/colors.xml`.

## 처음 설정 (앱 오른쪽 위 '설정')

| 항목 | 내용 |
|---|---|
| 내 이름 | 필수. 잔디 글에 기록자로 표시 (여러 명이 각자 폰에서 입력) |
| 차량 1, 2 이름 | 기본값 GV70, PV5. 차가 바뀌면 여기서 고친다 |
| 잔디 Webhook URL | 빌드 전에 local.properties의 `jandi.webhook`에 넣는다 (넣지 않으면 앱 설정 화면에서 입력) |
| ImgBB API 키 | 빌드 전에 local.properties의 `imgbb.key`에 넣는다 (api.imgbb.com 에서 로그인 후 무료 발급) |

설정 후 [잔디로 시험 메시지 보내기]로 연결을 확인한다.

### 여러 사람에게 나눠줄 때

웹훅 URL과 ImgBB 키는 앱에 들어 있으므로 다른 사람은 설치 후 이름만 입력하면 된다.
앱에 미리 넣은 값은 설정 화면에서 보이지 않는다.
`local.properties`(Git/공유 대상 아님)에 아래 두 줄을 추가하고 APK를 다시 빌드한다.

```
jandi.webhook=https://wh.jandi.com/connect-api/webhook/...
imgbb.key=발급받은키
```

## 사진은 왜 ImgBB에 올리나

잔디 Incoming Webhook은 파일을 직접 받지 않고 이미지 "주소(URL)"만 받는다.
그래서 사진을 ImgBB(무료 이미지 호스팅)에 먼저 올리고 그 주소를 잔디 글에 붙인다.
주소를 아는 사람은 사진을 볼 수 있다는 점만 알아두면 된다.

## 빌드와 설치

1. Android Studio에서 `File > Open`으로 이 폴더(KIC EVCHG)를 연다.
2. Gradle 동기화가 끝날 때까지 기다린다.
3. 폰을 USB(또는 무선) 디버깅으로 연결하고 실행(▶).
4. 다른 사람 폰에 깔 때는 `Build > Build App Bundle(s) / APK(s) > Build APK(s)`로 만든
   `app/build/outputs/apk/debug/app-debug.apk`를 보내 설치한다.

## 충전량 자동 인식

Google ML Kit 글자 인식(폰 안에서 동작)으로 화면 글자를 읽고 `KwhParser`가 이번 충전량을 고른다.
- "ver..." 줄(펌웨어 버전)은 버린다.
- 150 kWh가 넘는 값(누적량)은 버린다. (`KwhParser.MAX_SESSION_KWH`)
- 남은 숫자 중 가장 큰 글씨를 고른다. 화면의 큰 "20.68 kwh"가 이번 충전량, 작은 "1573.68 kwh"가 누적량이다.

## 코드 구조

```
app/src/main/java/com/tompark/evcharge/
  MainActivity.kt      촬영, 인식, 차량 선택, 전송
  SettingsActivity.kt  차량 이름, 웹훅 URL, ImgBB 키
  KwhParser.kt         OCR 결과에서 이번 충전량 고르기
  JandiClient.kt       ImgBB 업로드, 잔디 웹훅 전송
  ImageUtil.kt         사진 회전 보정, 축소
  Prefs.kt             설정 저장
app/src/test/...       KwhParser 단위 테스트
```

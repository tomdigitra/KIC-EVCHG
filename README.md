# KIC-EVCHG · 전기차 충전 기록

회사 전기차(GV70, PV5) 충전이 끝나면 충전기 완료 화면을 찍고, 충전량(kWh)을 자동 인식해
잔디(JANDI) "전기차 충전 기록" 토픽에 사진과 함께 올리는 앱입니다.

| 폴더 | 내용 |
|---|---|
| [`web/`](web/) | 설치 없는 웹앱 (Google Apps Script, 아이폰·안드로이드 공용). 최신 버전 |
| [`android/`](android/) | 안드로이드 네이티브 앱 (Kotlin, v0.3.0) |

## 비밀값

이 저장소에는 잔디 웹훅 URL과 ImgBB API 키가 들어 있지 않습니다.

- 웹앱: Apps Script 편집기에서 `Code.gs` 맨 위 `CONFIG`의 `WEBHOOK`, `IMGBB_KEY`에 넣습니다.
- 안드로이드: `android/local.properties`(Git 제외)에 아래 두 줄을 넣고 빌드합니다.
  ```
  jandi.webhook=https://wh.jandi.com/connect-api/webhook/...
  imgbb.key=발급받은키
  ```

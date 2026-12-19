# 지금 재생 중 (NowPlaying)

Spotify에서 재생 중인 곡을 Apple Music 느낌의 화면으로 보여 주는 개인용 안드로이드 앱입니다.

- 앨범아트를 크게 흐려 깐 배경(천천히 회전), 앨범아트 색으로 만든 그라데이션
- 큰 앨범아트 (일시정지하면 살짝 작아짐)
- 실시간 싱크 가사 (LRCLIB 공개 가사 DB) — 현재 줄 강조, 줄 터치하면 그 위치로 이동
- 재생/일시정지, 이전/다음, 재생바 드래그로 탐색

## 동작 방식
안드로이드의 미디어 세션 기능(잠금화면 음악 위젯이 쓰는 것)으로 Spotify의 재생 정보를 읽고 조작합니다.
Spotify 앱을 수정하지 않으며, Spotify 개발자 등록도 필요 없습니다. 곡 검색·보관함은 Spotify 앱에서 하세요.

## 요구 사항
- Android 12 이상 (흐림 효과 때문)
- 처음 실행 시 '알림 접근' 권한 허용

## 빌드
GitHub에 올리면 Actions가 자동으로 APK를 만들어 Releases에 올립니다.
로컬에서는 Android Studio로 열어 실행하면 됩니다.

## 폰트
Pretendard (SIL Open Font License 1.1) — https://github.com/orioncactus/pretendard

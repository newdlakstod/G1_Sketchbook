# 일기 내보내기 구현 계획

> **에이전트 작업자용:** superpowers:executing-plans로 단계별 실행. 사용자가 이 세션에서 바로 이어서 만들라고 했으므로
> 실행 방식은 다시 묻지 않는다. 단계는 체크박스로 추적한다.

**목표:** 일기를 폴라로이드, 액자 6종, 한 달 달력 포스터로 저장하는 기능을 넣는다.

**구조:** 위치 계산은 안드로이드에 기대지 않는 순수 함수(`ExportLayout.kt`)로 두고 단위 테스트한다. 이미지는
`ExportRenderers.kt`의 함수가 만들며 미리보기와 저장이 같은 함수를 쓴다. 화면 세 개는 `CleanCalendarScreen`의 가장
바깥에서 띄워 기기를 돌려도 상태가 남는다.

**기술:** Kotlin, Jetpack Compose, Android `Canvas`/`Bitmap`. 새 라이브러리는 없다.

**설계:** `docs/superpowers/specs/2026-12-31-diary-export-design.md`

## 전역 제약
- minSdk 24. 원래 일기 파일은 읽기만 한다. 저장 이미지의 색은 고정(다크 모드와 무관).
- `BrushView`는 고치지 않는다. `BrushControls`의 지금 동작은 바꾸지 않는다.
- 크기: 폴라로이드 1872×2872, 액자 2048×2730, 포스터 2048×2730.
- 파일 이름: `daymory_<날짜>_polaroid`, `daymory_<날짜>_frame`, `daymory_<연-월>_poster`
- 단계마다 `./gradlew.bat compileDebugKotlin testDebugUnitTest --console=plain -q`를 통과한 뒤 따로 커밋한다.
- 푸시, 배포, 에뮬레이터 설치는 하지 않는다.

## 파일
| 파일 | 변경 |
|---|---|
| `app/src/main/res/drawable-nodpi/frame_{antique,oval,rococo,deep,canvas,wood}.webp` | 새로 |
| `diary/export/ExportLayout.kt` | 새로. 좌표, 주 수, 자르는 위치, 그림 범위 |
| `diary/export/ExportRenderers.kt` | 새로. `renderFrame`, `renderMonthPoster`, `drawPolaroidCard`, `renderPolaroid` |
| `diary/export/ExportUi.kt` | 새로. 세 화면이 같이 쓰는 머리줄, 스위치, 저장 처리 |
| `diary/export/{FrameScreen,MonthPosterScreen,PolaroidScreen}.kt` | 새로 |
| `diary/DiaryScreens.kt` | 저장 창 아이콘 5개, 큰 달력 저장 버튼, 새 화면 연결, 예전 액자 코드 삭제 |
| `diary/DiaryRepository.kt` | `loadContentSampled(date, maxSide)` |
| `ui/Gallery.kt` | `saveImage(ctx, bmp, name): GallerySave(ok, message)` |
| `brush/BrushControls.kt` | 팔레트 팝업과 `AboveAnchor`를 `internal`로. 관리 버튼은 없앨 수 있게 |
| `preview/ExportPreviews.kt` | 새 화면 세 개의 미리보기 |
| `app/src/test/.../diary/export/ExportLayoutTest.kt` | 새로 |

## 단계 1: 위치 계산
**내놓는 것:** `ExportRect`, `FrameStyle`, `FrameSpec.cropTop(showDate): Float`, `PolaroidSpec`, `PosterSpec`,
`monthWeeks(firstDow, days): Int`, `inkBounds(pixels, w, h): ExportRect?`, `inkPlacement(paperW, paperH, ink, area): ExportRect`
- [x] 테스트: 2026년 2월 4주, 12월 5주, 8월 6주. 액자 자르는 범위가 이미지 안이고 그림 자리와 날짜를 포함. 폴라로이드의
      그리는 영역이 카드 안이고 사진과 안 겹침. `inkBounds`의 보통, 빈, 꽉 찬 그림. `inkPlacement`의 1.6배 제한
- [x] 실패 확인 → 구현 → 통과 확인

## 단계 2: 액자
**쓰는 것:** `FrameSpec`, `FrameStyle`. **내놓는 것:** `renderFrame(frame, style, diary, dateText, typeface): Bitmap`,
`FrameScreen(date, bitmap, loadFull, onClose)`, `ExportScaffold`, `ExportBody`, `SwitchPill`, `rememberExporter`
- [x] 보정본 6장을 품질 90 WebP로 바꿔 넣기
- [x] `saveImage`, 공통 화면 부품, `renderFrame`, `FrameScreen`
- [x] 저장 창을 3개+2개로 바꾸고 액자를 연결. `renderFramedDiaryBitmap`, `wobblyFramePath`와 이들만 쓰던 코드 삭제
- [x] 빌드, 테스트, 커밋

## 단계 3: 달력 포스터
**내놓는 것:** `PosterDay(bitmap, inkOnly)`, `renderMonthPoster(ctx, year, month, loadDay, checkActive): MonthPoster(bitmap, days)`,
`MonthPosterScreen(year, month, loadDay, onClose)`
- [x] `loadContentSampled`, 렌더러, 화면, 큰 달력 저장 버튼(세로는 오른쪽 위, 가로는 다음 달 화살표 옆)
- [x] 빌드, 테스트, 커밋

## 단계 4: 폴라로이드
**내놓는 것:** `drawPolaroidCard(canvas, photo, dateText, typeface)`, `renderPolaroid(photo, ink, dateText, typeface): Bitmap`,
`PolaroidScreen(date, bitmap, loadFull, onClose, previewMode)`
- [x] 두 번째 손가락을 막는 `SingleTouchFrame`, 투명 바탕의 `BrushView`(1472×456), 도구막대, 보기 전환, 나가기 확인
- [x] 빌드, 테스트, 커밋

## 단계 5: 점검
- [x] 설계 문서와 한 항목씩 대조, 전체 테스트와 `assembleDebug`, `PROGRESS.md` 갱신

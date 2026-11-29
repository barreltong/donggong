# Iris (Android) / 동공 (iOS)

`hitomi.la` 뷰어입니다. 안드로이드는 Jetpack Compose 기반의 Iris, iOS는 SwiftUI 기반의 동공으로 구성됩니다. 네트워크 요청, 검색, 이미지 주소 처리는 gomobile로 연결한 Go 코어를 공유합니다.

## Iris 주요 기능

- 상세·간략·격자 목록과 무한 스크롤·페이지 단위 탐색
- 태그를 캡슐로 확정하는 검색, 분류별 자동완성, 검색 기록, 작품 ID 조회
- `artist:` 분류를 유지하는 작가 자동완성, 공백·밑줄 처리, 제외 태그 검색
- 여성 태그는 분홍색, 남성 태그는 파란색, 일반 태그는 무채색으로 표시
- 즐겨찾기 안에 작품·태그·작가·서클을 통합하고 저장한 작품 안에서 태그 검색
- 웹툰·세로·가로·두 쪽 읽기와 읽기 방식 저장
- 작품 전체의 압축 이미지를 미리 저장하되, 현재 페이지를 우선 처리하고 동시에 받는 수를 제한하는 캐시
- 캐시 용량 제한과 오래된 이미지 정리, 캐시 삭제와 전체 데이터 초기화
- 한국어·영어 UI와 시스템·밝은·어두운·검은 테마
- `iris_backup.json` 즐겨찾기 내보내기와 기존 동공·Pupil 백업 가져오기

자동완성은 Pupil의 직접 입력 후보처럼 서버가 제공하는 순서를 유지합니다. 동일 후보를 제거하며, 작품 수나 이름으로 다시 정렬하지 않습니다.

## 저장소 구조

- `app/`: Iris 안드로이드 앱과 JVM·화면·저장소 검사
- `core/`: 두 앱이 공유하는 Go 네트워크·검색·이미지 처리 코어
- `art/`: Iris 아이콘 원본
- `ios/`: SwiftUI 기반 동공 앱과 회귀 검사

Iris의 설치 ID와 코드 패키지는 `io.github.barreltong.iris`입니다. 기존 동공과 별도로 설치할 수 있습니다. 이전 Iris에서 업데이트하면 `donggong.db`를 `iris.db`로 자동 이전하며 즐겨찾기·설정·기록을 보존합니다. 백업 JSON 구조도 기존 형식과 호환됩니다.

원본 GitHub 저장소 주소와 공유 Go 모듈의 식별자는 유지합니다. 자동 업데이트에서는 `iris-`로 시작하는 APK만 Iris 업데이트 후보로 사용합니다.

## 안드로이드 빌드

Java 17, Android SDK 35, Android NDK, `core/go.mod`에 지정된 Go 도구 환경이 필요합니다. Android SDK·NDK 경로를 설정한 뒤 저장소 루트에서 실행합니다.

```bash
cd core
go install golang.org/x/mobile/cmd/gomobile
go install golang.org/x/mobile/cmd/gobind
gomobile init
cd ..
./gradlew :app:bindGoCore
./gradlew :app:assembleDebug
```

`bindGoCore`는 네이티브 라이브러리의 16KB 페이지 정렬 옵션을 적용해 `app/libs/core.aar`를 생성합니다. AAR와 APK 같은 빌드 결과물은 Git에 포함하지 않습니다. APK는 `app/build/outputs/apk/debug/`에 생성됩니다.

릴리스 빌드는 서명 키와 `key.properties`의 `storeFile`, `storePassword`, `keyAlias`, `keyPassword` 설정이 필요합니다. 키 파일과 비밀번호는 Git에 올리지 않습니다.

```bash
./gradlew :app:assembleRelease
```

릴리스 워크플로는 안드로이드 결과물을 `iris-<태그>.apk`로, iOS 결과물을 `donggong-<태그>-unsigned.ipa`로 구분합니다.

## 검사

안드로이드 에뮬레이터 또는 기기를 연결한 상태에서 실행합니다.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest
cd core
go test -race -skip Integration ./...
```

Go의 `Integration` 검사는 실제 서비스에 요청하므로 네트워크 환경에 따라 결과가 달라질 수 있습니다.

## iOS 빌드

iOS 앱은 Xcode와 iOS 26 이상을 대상으로 합니다. Go 코어를 XCFramework로 생성한 뒤 Xcode 프로젝트를 엽니다.

```bash
cd core
gomobile bind -target=ios,iossimulator -iosversion=26.0 -o ../ios/Core.xcframework .
cd ..
open ios/Donggong.xcodeproj
```

실제 기기에서 실행하려면 Xcode의 Signing & Capabilities에서 개발 팀을 선택합니다.

```bash
xcodebuild -project ios/Donggong.xcodeproj -scheme Donggong \
  -destination 'generic/platform=iOS Simulator' build
```

# 추억 가계부 — Backend

> 오늘의 소비 기록과 그날의 추억(일기·사진)을 한 장의 카드로 남기는 가계부 서비스의 **백엔드 REST API 서버**입니다.

- 프론트엔드: [junhyeok0929/memoir-frontend](https://github.com/junhyeok0929/memoir-frontend)
- 개인 프로젝트로 기획과 백엔드 개발을 진행했습니다.

---

## 🛠 Tech Stack

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 17 |
| 프레임워크 | Spring Boot 3.5.6 (Spring Web, Spring Data JPA, Spring Security) |
| 인증 | JWT (jjwt 0.12.3, HS256) + Spring Security 필터 |
| 데이터베이스 | MySQL, H2 (runtime 의존성 포함) |
| 빌드 도구 | Gradle 8.14.3 (Wrapper) |
| 기타 | Lombok |

## 📂 패키지 구조

```text
com.memoir.accountbook
├── AccountbookApplication.java
├── Member / Transaction / Diary / FavoriteTransaction / TransactionType   # JPA 엔티티
├── WebConfig.java                     # CORS, /uploads/** 정적 리소스 매핑
├── config/SecurityConfig.java         # SecurityFilterChain, CORS, BCryptPasswordEncoder
├── controller/                        # MemberController, TransactionController, FavoriteController
├── dto/                               # 요청·응답 DTO
├── exception/                         # CustomException, ErrorCode, ErrorResponse, GlobalExceptionHandler
├── jwt/                               # JwtTokenProvider, JwtAuthenticationFilter
├── repository/                        # Spring Data JPA 리포지토리
├── service/                           # MemberService, TransactionService, FavoriteService
└── util/SecurityUtil.java             # SecurityContext에서 로그인한 사용자 이메일 조회
```

## 🗃 데이터 모델

```mermaid
erDiagram
    MEMBER ||--o{ TRANSACTION : "작성"
    MEMBER ||--o{ FAVORITE_TRANSACTIONS : "등록"
    TRANSACTION ||--o| DIARY : "1:1 (diary_id)"
```

- **`Member`** — 이메일(unique), BCrypt로 해시한 비밀번호, 닉네임, 가입 시각
- **`Transaction`** — 거래일, 유형(`INCOME` / `EXPENSE` / `TRANSFER`), 금액, 카테고리, 회원(N:1), 일기(1:1)
- **`Diary`** — 제목, 내용, 사진 파일명(`imageUrl`), 작성 시각 · `Transaction`과 1:1이며 `CascadeType.ALL` + `orphanRemoval = true`로 함께 저장·삭제됩니다.
- **`FavoriteTransaction`** — 반복 입력용 즐겨찾기 템플릿(이름, 유형, 금액, 카테고리)

### Diary 엔티티 안내

`Diary` 엔티티(`diary` 테이블)는 스키마에 존재하고 거래와 1:1로 연결되어 저장됩니다.
다만 현재는 **별도의 `DiaryController` / `DiaryService` / `DiaryRepository`가 없고**, 일기 작성·수정·삭제는 거래 API(`POST` / `PUT` / `DELETE /api/transactions`)의 `diaryTitle`, `diaryContent`, `imageUrl` 필드로 거래와 함께 처리됩니다.
일기만 따로 다루는 독립적인 일기 CRUD API는 다음 작업으로 분리할 예정입니다.

## 🔐 인증 흐름 (JWT)

1. `POST /api/members/signup` — 비밀번호를 `BCryptPasswordEncoder`로 해시해 저장
2. `POST /api/members/login` — 이메일·비밀번호 확인 후 JWT 발급 (`accessToken`, HS256, 유효 시간 1시간)
3. 요청이 오면 `JwtAuthenticationFilter`(`OncePerRequestFilter`)가 `Authorization: Bearer {token}` 헤더의 토큰을 검증하고, 통과하면 이메일을 principal로 `SecurityContext`에 등록
4. `SecurityConfig` — 세션을 쓰지 않는 `STATELESS` 구성. `/api/members/signup`, `/api/members/login`, `/h2-console/**`, `/uploads/**`만 `permitAll`이고 나머지는 인증 필요
5. 컨트롤러는 `SecurityUtil.getCurrentUserEmail()`로 로그인한 이메일을 꺼내고, 서비스는 거래 단건 조회·수정·삭제 시 `member.email`과 비교해 본인 소유인지 확인

> 현재는 Access Token만 있고 Refresh Token은 없습니다. 토큰이 1시간 뒤 만료되면 다시 로그인해야 하며, Refresh Token(Redis 저장 등) 도입이 다음 개선 목표입니다.

## 📡 API

모든 응답은 JSON입니다. 인증이 필요한 API는 `Authorization: Bearer {accessToken}` 헤더를 붙입니다.

### 회원 `/api/members`

| Method | Path | 설명 | 인증 |
|---|---|---|---|
| POST | `/api/members/signup` | 회원가입 (`email`, `password`, `nickname`) | 불필요 |
| POST | `/api/members/login` | 로그인 → `{ "accessToken": "..." }` | 불필요 |

### 거래·일기 `/api/transactions`

| Method | Path | 설명 |
|---|---|---|
| POST | `/api/transactions` | 거래 생성 (선택: `diaryTitle`, `diaryContent`, `imageUrl`을 함께 보내면 일기도 저장) |
| GET | `/api/transactions/daily?date=yyyy-MM-dd` | 하루치 거래 목록 |
| GET | `/api/transactions/monthly?year=2026&month=3` | 한 달 거래 목록 |
| GET | `/api/transactions/summary/monthly?year=2026&month=3` | 월 합계(수입·지출)와 카테고리별 합계 |
| GET | `/api/transactions/{transactionId}` | 거래 단건 조회 (본인 것만) |
| PUT | `/api/transactions/{transactionId}` | 거래 수정 (본인 것만, 일기 내용도 함께 갱신) |
| DELETE | `/api/transactions/{transactionId}` | 거래 삭제 (본인 것만, 연결된 일기도 함께 삭제) |
| GET | `/api/transactions/search?query=...` | 카테고리·일기 제목·일기 내용 키워드 검색 |
| POST | `/api/transactions/upload` | 이미지 업로드 (`multipart/form-data`, 필드명 `file`) → 저장된 파일명 반환 |

거래 생성·수정 요청 본문 예시:

```json
{
  "transactionDate": "2026-03-25",
  "type": "EXPENSE",
  "amount": 8500,
  "category": "식비",
  "diaryTitle": "점심에 먹은 국밥",
  "diaryContent": "비 오는 날엔 역시 돼지국밥",
  "imageUrl": "업로드 API가 반환한 파일명"
}
```

### 즐겨찾기 `/api/favorites`

| Method | Path | 설명 |
|---|---|---|
| GET | `/api/favorites` | 내 즐겨찾기 목록 |
| POST | `/api/favorites` | 즐겨찾기 생성 (`templateName`, `type`, `amount`, `category`) |
| DELETE | `/api/favorites/{favoriteId}` | 즐겨찾기 삭제 |

### 업로드 이미지

`POST /api/transactions/upload`로 저장한 파일은 `app.upload.dir` 디렉터리에 UUID 파일명으로 저장되고, `GET /uploads/{파일명}`으로 인증 없이 조회할 수 있습니다.

## ⚠️ 예외 처리

`GlobalExceptionHandler`(`@RestControllerAdvice`)가 예외를 HTTP 상태와 응답으로 변환합니다.

| 예외 | HTTP 상태 | 응답 |
|---|---|---|
| `CustomException` (예: `EMAIL_ALREADY_EXISTS`, `MEMBER_NOT_FOUND`, `INVALID_PASSWORD`) | `ErrorCode`에 정의된 상태 (409 / 404 / 400) | `{ "status": 409, "message": "이미 존재하는 이메일입니다." }` |
| `IllegalArgumentException` | 400 | 평문 메시지 |
| 그 외 `Exception` | 500 | 평문 메시지 |

## 🚀 실행하기

### 1. 사전 준비

- JDK 17
- MySQL 데이터베이스(`memoir_db`)와 계정

### 2. 설정 (환경 변수)

`src/main/resources/application.properties`는 아래 환경 변수를 읽고, 값이 없으면 로컬 개발용 기본값을 사용합니다. 변수 이름과 예시는 [`src/main/resources/application-example.properties`](src/main/resources/application-example.properties)에 정리해 두었습니다.

| 환경 변수 | 설명 | 기본값 |
|---|---|---|
| `DB_URL` | MySQL JDBC URL | `jdbc:mysql://localhost:3306/memoir_db?serverTimezone=Asia/Seoul&characterEncoding=UTF-8` |
| `DB_USERNAME` | DB 사용자명 | `memoir_user` |
| `DB_PASSWORD` | DB 비밀번호 | (빈 값) |
| `JWT_SECRET` | JWT 서명 키 (HS256, **32바이트 이상**) | 로컬 개발용 임시 문자열 |
| `UPLOAD_DIR` | 업로드 이미지 저장 디렉터리 | `./uploads` |
| `CORS_ALLOWED_ORIGINS` | CORS 허용 origin (쉼표로 구분) | `http://localhost:3000,http://127.0.0.1:3000` |
| `SERVER_PORT` | 서버 포트 | `8088` |

> **보안 주의:** 실제 비밀번호와 JWT 서명 키는 저장소에 커밋하지 않습니다. `JWT_SECRET` 기본값은 로컬 개발용이므로 실제 배포에는 새로 발급한 32바이트 이상의 값을 사용하세요. 예전에 `application.properties`에 커밋된 값은 Git 이력에 남아 있으므로, 실제 서비스에 쓴다면 반드시 **새 값으로 교체**해야 합니다.

### 3. 실행

```bash
./gradlew bootRun    # Windows: gradlew.bat bootRun
```

기본 포트는 `8088`입니다.

### 4. 프론트엔드 연결

[memoir-frontend](https://github.com/junhyeok0929/memoir-frontend)에서 `REACT_APP_API_URL`을 이 서버 주소(예: `http://localhost:8088`)로 설정해 실행합니다.

## 📌 알려진 한계 / 개선 예정

- Refresh Token이 없어 1시간마다 다시 로그인해야 합니다.
- 일기(`Diary`)가 거래 API에 묶여 있어 일기만 따로 조회·작성하는 API가 없습니다.
- 이미지 업로드는 로컬 디스크에 저장하며, 파일 크기·형식 검증이 아직 없습니다.
- 자동화된 테스트는 컨텍스트 로딩 테스트(`contextLoads`) 하나만 있습니다.

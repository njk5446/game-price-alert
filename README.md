# GG Alert | 스팀 게임 가격 알림

찜한 스팀 게임이 원하는 가격까지 내려가면 구매 링크를 이메일로 받을 수 있습니다.

[서비스 바로가기](https://ggalert.duckdns.org) · [구현 과정](#구현-과정) · [ERD](#erd) · [API](#api) · [배포](#배포) · [실행 방법](#실행-방법)

## 주요 기능

- **게임 검색** · 영문 제목으로 검색하거나 할인 목록에서 게임 찾기
- **가격 비교** · 현재가, 역대 최저가, 가격 변동 차트 확인
- **찜 목록** · 게임별 목표가 설정 및 변경
- **이메일 알림** · 30분마다 가격 확인, 5분마다 대기 중인 알림 발송

### 알림 기준

가격이 더 내려가도 메일을 반복해서 보내지 않습니다. 목표가를 초과했다가 다시 내려오면 새 알림을 보냅니다.

| 가격 변화 | 목표가 10,000원 기준 |
|---|---|
| 15,000원 → 9,000원 | **첫 알림** |
| 9,000원 → 8,000원 | 없음 |
| 8,000원 → 12,000원 | 없음 |
| 12,000원 → 9,500원 | **다시 알림** |

## 기술 스택

| 구분 | 기술 |
|---|---|
| 백엔드 | Java 21, Spring Boot, Spring Data JPA, Spring Security, PostgreSQL |
| 프론트엔드 | React, TypeScript, Vite, Chart.js |
| 테스트 | JUnit, Mockito, Testcontainers |
| 배포 | GitHub Actions, AWS EC2, Docker Compose, Caddy, Nginx |
| 외부 연동 | [IsThereAnyDeal API](https://docs.isthereanydeal.com/) (ITAD), 네이버 SMTP |

## 구현 과정

### 가격 확인과 이메일 발송 분리

메일 발송에 실패해도 가격과 알림 기록이 남도록 두 작업을 분리했습니다.

- **30분마다 가격 확인** · 목표가에 도달하면 [가격 변경과 발송 대기 알림](backend/src/main/java/com/dymun/pricealert/pricecheck/service/PriceCheckProcessor.java)을 한 트랜잭션에 저장합니다. 알림 저장에 실패하면 가격 변경도 취소됩니다.
- **5분마다 이메일 발송** · [발송 작업](backend/src/main/java/com/dymun/pricealert/notification/service/NotificationSender.java)은 대기 중인 알림만 가져옵니다. 메일을 보내지 못하면 다음 주기에 다시 시도하고, 5회 실패하면 재시도를 중단합니다.

### 가격 확인 배치 성능 개선

**1. 게임별 가격 검색**

| 작업 | 변경 전 | 변경 후 |
|---|---|---|
| 중복 게임 제거 | ID를 추가할 때마다 목록 검색 | 중복을 허용하지 않는 `LinkedHashSet`에 ID 저장 |
| 가격 찾기 | 찜마다 가격 목록을 처음부터 검색 | 게임 ID별로 가격을 저장한 `HashMap`에서 바로 조회 |

단위 테스트에서 내부 처리 시간은 **21.74ms → 1.57ms**로 줄었습니다. 하지만 DB 조회와 저장까지 포함한 통합 테스트에서는 전체 배치 시간에 큰 차이가 없었습니다.

**2. 찜 한 건마다 반복되던 회원·게임 조회**

PostgreSQL에서 실행된 SQL을 확인하니 최신 목표가를 읽으려고 찜을 다시 조회할 때마다 회원과 게임도 따로 조회했습니다. 가격 비교에는 두 정보가 필요 없어 [찜의 회원·게임 연관관계](backend/src/main/java/com/dymun/pricealert/watchlist/entity/Watchlist.java)를 즉시 로딩에서 지연 로딩으로 변경했습니다.

| 통합 테스트 | 변경 전 (EAGER) | 변경 후 (LAZY) |
|---|---:|---:|
| 회원 추가 조회 | 10,000회 | 0회 |
| 게임 추가 조회 | 10,000회 | 0회 |
| 조회·수정·등록 SQL 합계 | 41,001회 | 21,001회 |
| 배치 처리 시간 | 21.00초 | 16.79초 |

찜 1만 건, 게임 1천 종 기준으로 **SQL 실행 횟수는 약 49%, 배치 처리 시간은 약 20%** 줄었습니다. 두 테스트 모두 로컬에서 외부 API 통신을 제외하고 측정했습니다.

<details>
<summary>측정 조건과 테스트 코드</summary>

**단위 테스트** · Java 21에서 DB 작업을 제외하고 게임 ID 중복 제거와 가격 검색 방식을 비교했습니다. 아래는 각 조건에서 9회 측정한 중앙값입니다.

| 찜 수 | 고유 게임 수 | 변경 전 | 변경 후 |
|---:|---:|---:|---:|
| 1,000 | 100 | 0.752ms | 0.623ms |
| 10,000 | 1,000 | 21.740ms | 1.573ms |
| 10,000 | 10,000 | 205.968ms | 5.649ms |

[Set·Map 변경 내역](https://github.com/njk5446/game-price-alert/commit/016a5ef684f9f81f36a8c0e0e618db82689e0d87) · [단위 테스트](backend/src/test/java/com/dymun/pricealert/pricecheck/service/PriceCheckServiceTest.java)

**통합 테스트** · Testcontainers로 PostgreSQL 16을 실행하고 동일한 가격 데이터로 찜 1만 건을 갱신했습니다. 매번 발송 대기 알림 1천 건이 저장됐는지 검증했습니다. SQL 횟수는 `pg_stat_statements`로 집계하고, 배치 시간은 로딩 방식별로 3회 측정한 중앙값을 사용했습니다.

[지연 로딩 변경 내역](https://github.com/njk5446/game-price-alert/commit/99e6ce64942c24c75d92d0818ea231400d04f867) · [통합 테스트](backend/src/test/java/com/dymun/pricealert/pricecheck/service/PriceCheckBenchmarkIntegrationTest.java)

</details>

### 동일한 게임의 중복 저장 방지

두 사용자가 아직 DB에 없는 게임을 동시에 찜하면 두 요청 모두 같은 게임을 새로 저장하려고 할 수 있습니다. 게임 ID(`itad_id`)에 유일성 제약을 걸어 한 건만 저장되도록 했습니다.

중복으로 저장에 실패한 요청은 먼저 등록된 게임을 다시 조회해 새 트랜잭션에서 [찜 등록을 한 번 더 시도](backend/src/main/java/com/dymun/pricealert/watchlist/service/WatchlistService.java)합니다. 가격은 DB 저장 전에 조회해 둔 값을 그대로 사용합니다.

### 가격 확인과 목표가 수정 간 동시성 제어

현재가가 9,000원일 때 목표가를 10,000원에서 5,000원으로 낮추면 알림이 필요 없습니다. 그런데 가격 확인 작업이 변경 전 목표가를 기준으로 알림을 만들 수 있었습니다.

한 작업이 찜 정보를 수정하는 동안 다른 작업은 기다리도록 DB에 **비관적 락**을 적용했습니다. 가격 확인 작업은 외부에서 가격을 받아온 뒤에만 잠금을 걸어 최신 목표가를 읽습니다.

| 먼저 끝난 작업 | 다음 작업의 처리 |
|---|---|
| 목표가 수정 | 새 목표가 5,000원보다 현재가가 높아 알림을 만들지 않음 |
| 가격 확인 | 목표가를 수정하면서 이전 기준으로 만든 대기 알림을 취소 |

[PostgreSQL 통합 테스트](backend/src/test/java/com/dymun/pricealert/pricecheck/service/PriceCheckProcessorIntegrationTest.java)에서 두 작업을 동시에 실행하고 각 작업이 먼저 잠금을 얻는 경우를 모두 확인했습니다. 두 경우 모두 발송 대기 중인 알림은 0건이었습니다.

## ERD

회원 1명이 여러 게임을 찜할 수 있고, 게임 1개도 여러 회원의 찜 목록에 들어갈 수 있습니다. 게임 정보는 한 번만 저장하고, 각 회원이 정한 목표가는 찜 목록에 따로 저장합니다.

아래 그림은 주요 테이블과 컬럼을 보여줍니다. 관계선에서 `||`는 한 건, `o{`는 0건 이상을 뜻합니다.

```mermaid
erDiagram
    USERS ||--o{ WATCHLIST : ""
    GAMES ||--o{ WATCHLIST : ""
    USERS ||--o{ NOTIFICATIONS : ""
    GAMES ||--o{ NOTIFICATIONS : ""

    USERS {
        bigint id PK
        string email UK
        timestamp password_changed_at
    }
    GAMES {
        bigint id PK
        uuid itad_id UK
        string title
        string box_art_url
    }
    WATCHLIST {
        bigint id PK
        bigint user_id FK
        bigint game_id FK
        int target_price
        int current_price
        boolean is_below_target
        timestamp last_checked_at
    }
    NOTIFICATIONS {
        bigint id PK
        bigint user_id FK
        bigint game_id FK
        int price_at_notification
        string deal_url
        string status
        int attempt_count
    }
    EMAIL_VERIFICATION {
        bigint id PK
        string email
        string purpose
        timestamp expires_at
        string proof_token
    }
```

- **찜 목록**(`watchlist`)에는 회원과 게임의 조합을 한 번만 저장해 중복 등록을 막습니다.
- **알림**(`notifications`)에는 목표가에 도달한 시점의 가격과 구매 링크를 저장합니다.
- **이메일 인증**(`email_verification`)은 가입 전에도 필요하므로 회원 정보와 분리했습니다.

## API

게임 목록과 상세 정보는 로그인 없이 조회할 수 있습니다. 찜 목록, 내 정보 조회, 회원 탈퇴 요청에는 로그인할 때 받은 토큰을 `Authorization: Bearer <토큰>` 형식으로 넣습니다.

### 게임

| 메서드 | 경로 | 기능 |
|---|---|---|
| GET | `/api/games/deals` | 게임 검색, 할인 필터, 정렬 |
| GET | `/api/games/{itadId}/detail` | 현재가, 역대 최저가, 가격 이력, 구매 링크 조회 |

### 찜 목록

| 메서드 | 경로 | 기능 |
|---|---|---|
| GET | `/api/watchlist` | 내 찜 목록 조회 |
| POST | `/api/watchlist` | 게임 ID와 목표가로 찜 등록 |
| PUT | `/api/watchlist/{watchlistId}` | 목표가 수정 |
| DELETE | `/api/watchlist/{watchlistId}` | 찜 삭제 |

### 회원 및 인증

회원가입과 비밀번호 재설정은 이메일로 받은 인증번호를 확인한 뒤, 발급된 일회용 토큰으로 완료합니다.

| 메서드 | 경로 | 기능 |
|---|---|---|
| POST | `/api/auth/send-code` | 가입 인증번호 발송 |
| POST | `/api/auth/verify-code` | 인증번호 확인 후 `signupToken` 발급 |
| POST | `/api/auth/signup` | 회원가입 (`signupToken` 필요) |
| POST | `/api/auth/login` | 로그인 및 JWT 발급 |
| POST | `/api/auth/password-reset/send-code` | 비밀번호 재설정 인증번호 발송 |
| POST | `/api/auth/password-reset/verify-code` | 인증번호 확인 후 `resetToken` 발급 |
| POST | `/api/auth/password-reset` | 비밀번호 재설정 (`resetToken` 필요) |
| GET | `/api/users/me` | 내 정보 조회 |
| DELETE | `/api/account` | 비밀번호 확인 후 회원 탈퇴 |

## 배포

AWS EC2 한 대에서 서비스를 운영합니다. Nginx가 웹 화면을 제공하고, `/api`로 시작하는 요청은 Spring Boot로 전달합니다.

```text
브라우저 → Caddy(HTTPS) → Nginx
                         ├─ /     → React 정적 파일
                         └─ /api  → Spring Boot → PostgreSQL
```

1. `main`에 push하면 [GitHub Actions](.github/workflows/backend-ci.yml)가 백엔드를 빌드하고 테스트합니다.
2. 테스트를 통과하면 GitHub Actions를 실행하는 서버의 IP에만 임시로 SSH 접속을 허용합니다.
3. [EC2 배포 스크립트](ops/gg-alert-deploy)가 테스트를 통과한 코드가 여전히 `main`의 최신 버전인지 확인한 뒤 Docker Compose로 빌드하고 실행합니다.
4. [Nginx](frontend/nginx.conf)를 통해 백엔드 상태를 확인합니다. `/actuator/health`가 `UP`을 반환하면 배포에 성공한 것으로 판단합니다.
5. 배포 성공 여부와 관계없이 임시 SSH 규칙 삭제를 시도합니다.

## 실행 방법

Docker Compose를 준비한 뒤 프로젝트 최상위 폴더에 `.env` 파일을 만들고 아래 값을 채웁니다.

- `DB_PASSWORD` · 로컬 PostgreSQL에 사용할 비밀번호

- `ITAD_API_KEY` · IsThereAnyDeal API 키
- `MAIL_USERNAME`, `MAIL_PASSWORD` · 네이버 SMTP 계정과 비밀번호
- `JWT_SECRET` · 32바이트 이상의 무작위 문자열

```dotenv
DOMAIN=localhost
DB_PASSWORD=
ITAD_API_KEY=
MAIL_USERNAME=
MAIL_PASSWORD=
JWT_SECRET=
```

```bash
docker compose up -d --build
```

[https://localhost](https://localhost)에서 확인할 수 있습니다. 로컬 인증서로 인해 브라우저에 경고가 표시될 수 있습니다.

### 백엔드 테스트

JDK 21과 Docker가 필요합니다. 테스트를 시작하면 Testcontainers가 테스트용 PostgreSQL을 따로 실행합니다.

```bash
cd backend
./gradlew test
```

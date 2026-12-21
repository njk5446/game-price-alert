# 게임 가격 알림 서비스 (pricealert)

사고 싶은 스팀 게임을 찜하고 목표가를 정해두면, 가격이 그 이하로 떨어졌을 때 이메일로 알려주는 서비스.
[IsThereAnyDeal(ITAD) API](https://docs.isthereanydeal.com/)로 가격을 조회하고, 30분마다 찜 목록의 가격을 확인해 알림을 기록하고, 5분마다 보내지 못한 알림을 이메일로 발송.

## 목차

- [왜 만들었나](#왜-만들었나)
- [주요 기능](#주요-기능)
- [기술 스택](#기술-스택)
- [시작하기](#시작하기)
- [API](#api)
- [아키텍처](#아키텍처)
- [설계 결정](#설계-결정)
- [ERD](#erd)
- [알려진 한계](#알려진-한계)

## 왜 만들었나

처음엔 쇼핑몰 상품 가격을 추적하는 서비스를 만들려고 함. 근데 상품의 과거 가격 이력까지 받아올 수 있는 API를 못 구했고, 약관상 가격을 DB에 저장하는 게 이용약관 상 제한된 곳이 많았음. 게임은 ITAD에서 현재가뿐 아니라 과거 가격 이력까지 받아올 수 있어서, 게임 가격 알림 서비스로 전환.

## 주요 기능

- **이메일 인증 회원가입**: 가입 전에 이메일로 받은 6자리 번호를 확인해야 가입할 수 있음. 번호는 5분간 유효하고 5번까지만 틀릴 수 있으며(남은 횟수를 안내), 5번을 넘기면 그 이메일은 10분간 인증과 번호 재발송이 막힘. 다시 받기는 30초 간격으로 제한함. 인증 후 10분 안에 가입해야 하고, 서버가 가입 요청 때 인증 여부를 다시 확인함. 이미 가입된 이메일이면 번호를 보내지 않음.
- **비밀번호 재설정**: 가입된 이메일로 6자리 번호를 받아 확인하면 서버가 일회용 토큰을 주고, 그 토큰과 새 비밀번호를 함께 보내야 변경됨. 번호 규칙(5분, 5번 제한, 30초 간격)은 가입과 같고, 가입 여부가 드러나지 않도록 어떤 이메일이든 같은 응답과 같은 오류 문구를 씀.
- **비밀번호 정책**: 8~64자, 영문, 숫자, 특수문자를 모두 포함하고 한글과 공백은 쓸 수 없음. 가입 화면은 입력칸을 벗어나면 바로 검증 결과를 보여 주고, 비밀번호 확인 입력칸을 제공함. 이메일은 한 칸에 입력하고(도메인 오타는 인증 메일이 오지 않아 바로 알 수 있음), 인증번호는 화면 위에 뜨는 작은 창(모달)에서 입력함.
- **로그인**: 로그인하면 JWT 액세스 토큰(30분)을 발급하고 이후 요청은 `Authorization: Bearer` 헤더로 인증함. 비밀번호는 BCrypt로 암호화하고, 입력은 Bean Validation으로 검증함.
- **게임 검색 / 상세조회**: 제목으로 검색(ITAD 검색은 영어 제목 기준)하고, 상세에서 현재가, 역대 최저가(전체/1년/3개월), 가격 변동 이력(할인 구간을 색으로 보여 주는 차트와 할인 기록 표), 스토어 구매 링크를 보여줌. 상세조회와 할인 목록은 5분간 캐시함.
- **찜하기**: 목표가와 함께 찜하고, 목표가 수정과 찜 삭제가 가능함. 목표가는 직접 입력하거나 정가 기준 슬라이더로 정하고, 찜 목록에서 현재가, 목표가, 도달 여부와 스토어 구매 링크를 확인함. 이미 찜한 게임이면 409를 응답함. 목표가를 수정하거나 찜을 삭제하면 아직 보내지 않은 알림은 취소함.
- **가격 확인**: 30분마다 찜 목록 전체의 가격을 일괄 조회해 현재가, 정가, 구매 링크를 저장하고, 목표가 이하로 새로 떨어진 순간에만 알림을 기록함.
- **알림 발송**: 기록된 알림을 5분마다 이메일로 발송하고(스토어 구매 링크 포함), 실패하면 재시도함. 5번 실패하면 FAILED 처리함. 발송 직전에 취소 여부를 다시 확인해 취소된 알림은 보내지 않음.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Backend | Java 21, Spring Boot 4.1.2, Spring Data JPA, Spring Security, JWT(jjwt), Bean Validation |
| Frontend | React 19, TypeScript, Vite, React Router, axios, Chart.js |
| DB | PostgreSQL |
| 배포 | Docker, Docker Compose, Nginx, Caddy(HTTPS), AWS EC2 |
| 캐시 | Spring Cache, Caffeine |
| 외부 연동 | IsThereAnyDeal(ITAD) API, 네이버 SMTP |
| API 문서 | springdoc-openapi (Swagger UI) |
| 테스트 | JUnit 5, Mockito, AssertJ |
| 기타 | Lombok, Gradle |

## 시작하기

### 저장소 구조

```
price-alert/
├─ backend/              Spring Boot API 서버 (Gradle, Dockerfile)
├─ frontend/             React + TypeScript 웹 화면 (Vite, Dockerfile, nginx.conf)
├─ docs/                 ERD 등 문서
├─ Caddyfile             HTTPS 설정 (Caddy가 인증서를 받고 요청을 프론트엔드로 넘김)
└─ docker-compose.yml    백엔드, 프론트엔드(Nginx), PostgreSQL, Caddy를 한 번에 실행
```

### 사전 준비

- Docker (Compose로 전체 실행할 때)
- JDK 21, Node.js (로컬에서 개발할 때)
- [ITAD API 키](https://docs.isthereanydeal.com/)
- 메일 발송에 쓸 SMTP 계정

### 설정

`backend/src/main/resources/application.properties`에는 비밀 값을 적지 않고 `${환경변수}` 자리표시자만 둠. 이 파일은 JAR과 Docker 이미지에 들어가므로 실제 값이 들어가면 안 되기 때문임. 실제 값은 실행 방식에 따라 아래에서 넣음.

**반드시 넣어야 하는 값** (기본값이 없어서, 빠지면 앱이 시작되지 않음)

| 환경변수 | 설명 |
|---|---|
| `DB_PASSWORD` | DB 비밀번호 |
| `ITAD_API_KEY` | ITAD API 키 |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | 메일 발송 계정 |
| `JWT_SECRET` | JWT 서명 키 (32바이트 이상의 무작위 문자열) |
| `DOMAIN` | (Docker Compose 전용) 접속 주소. 서버는 실제 도메인, 로컬은 `localhost` |

**기본값이 있는 값** (넣지 않으면 기본값으로 동작하고, 바꾸고 싶을 때만 넣음)

| 환경변수 | 설명 | 기본값 |
|---|---|---|
| `DB_URL`, `DB_USERNAME` | DB 주소와 사용자명 | 로컬 PostgreSQL (Docker Compose에서는 `docker-compose.yml`이 지정) |
| `PRICECHECK_CRON` | 가격 확인 주기 | 30분마다 |
| `NOTIFICATION_CRON` | 알림 발송 주기 | 5분마다 |

그 밖의 설정(`spring.jpa.hibernate.ddl-auto` 등)은 `application.properties`에 그대로 있고, `itad.api.connect-timeout`, `read-timeout`은 기본값이 3초와 10초임.

| 실행 방식 | 비밀 값을 넣는 곳 | git |
|---|---|---|
| Docker Compose | 저장소 루트의 `.env` | 제외 |
| 로컬 개발(IntelliJ, Gradle) | `backend/config/application.properties` (같은 키를 실제 값으로 적음) | 제외 |

### 실행

**Docker Compose로 전체 실행**

루트에 `.env` 파일을 만들고 위 표의 필수 값 5개(`DB_PASSWORD`, `ITAD_API_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `JWT_SECRET`)와 `DOMAIN`(로컬은 `DOMAIN=localhost`)을 `이름=값` 형태로 적은 뒤 실행함.

```bash
docker compose up --build
```

- 접속: https://localhost (Caddy가 HTTPS를 받아 Nginx로 넘기고, Nginx가 화면을 주며 `/api` 요청은 백엔드로 넘김). 로컬에서는 Caddy가 만든 자체 인증서라 브라우저 경고가 뜰 수 있음.
- 컨테이너는 `caddy`, `frontend`(Nginx), `backend`, `db`(PostgreSQL) 네 개이고, 밖으로 열리는 포트는 80번과 443번뿐임.
- DB 데이터는 볼륨(`pgdata`)에 저장되어 컨테이너를 지워도 남음.
- 네 서비스 모두 `restart: unless-stopped`라서, Docker나 서버가 재시작돼도 직접 멈추지 않은 컨테이너는 다시 뜸.

**로컬에서 개발**

Compose의 `db`는 밖으로 포트를 열지 않으므로, 로컬에서 실행한 백엔드(기본 접속 주소 `localhost:5432`)는 Compose의 DB에 붙지 못함. 개발용 PostgreSQL을 별도 컨테이너로 한 번 만들어 둠. 비밀번호는 `backend/config/application.properties`의 `DB_PASSWORD`와 같게 함.

```bash
# 개발용 PostgreSQL 만들기 (처음 한 번만)
docker run -d --name pricealert-db --restart unless-stopped \
  -e POSTGRES_DB=pricealert -e POSTGRES_PASSWORD=<DB_PASSWORD> \
  -p 5432:5432 postgres:16

# 이미 만들어 둔 경우 시작만
docker start pricealert-db

# 백엔드 실행 (http://localhost:8080), backend 폴더에서 실행해야 config/ 설정을 읽음
cd backend
./gradlew bootRun

# 프론트엔드 실행 (http://localhost:5173)
cd frontend
npm install
npm run dev
```

개발 중에는 Vite 개발 서버가 `/api` 요청을 백엔드(`localhost:8080`)로 넘겨줌.

### 서버 배포 (AWS EC2)

EC2 한 대에서 Docker Compose로 같은 구성을 실행함. 서버에는 저장소를 `git clone`해 두고 `.env`만 서버에 따로 둠(git에는 없음).

```bash
# 로컬에서 git push 한 뒤, 서버에서
cd game-price-alert
git pull
docker compose up -d --build
```

- **HTTPS와 주소**: 무료 서브도메인(DuckDNS)을 탄력적 IP(Elastic IP)에 연결하고, Caddy가 Let's Encrypt 인증서를 자동으로 받아 갱신함. 보안 그룹은 80, 443번을 열고 SSH(22번)는 내 IP에서만 허용함. 인증서는 `caddy_data` 볼륨에 보관해 컨테이너를 다시 만들어도 재발급하지 않음.
- **메모리**: 컨테이너가 쓰는 메모리를 `docker stats`로 확인한 값은 frontend 약 4MiB, backend 약 340MiB, db 약 44MiB로 합계 약 390MiB임(Caddy 추가 전에 측정).
- **DB 위치**: 별도 관리형 DB(RDS) 대신 같은 서버의 컨테이너 안에서 `pgdata` 볼륨에 저장함. 비용을 줄이려는 선택이고, 대신 백업은 직접 해야 함(아래 알려진 한계).
- **메일**: 서버에서도 네이버 SMTP로 발송이 되는 것을 로그(`알림 발송 완료`)와 받은 메일로 확인함.

### 테스트

```bash
cd backend
./gradlew test
```

### API 문서

로컬 개발 환경에서는 서버 실행 후 Swagger UI에서 전체 명세를 확인할 수 있음. Docker Compose 실행(운영 설정)에서는 API 구조 노출을 줄이기 위해 꺼 둠.

```
http://localhost:8080/swagger-ui.html
```

## API

| Method | 경로 | 설명 | 로그인 |
|---|---|---|---|
| POST | `/api/auth/send-code` | 이메일 인증번호 발송 (`email`, 이미 가입된 이메일이면 거부) | 불필요 |
| POST | `/api/auth/verify-code` | 이메일 인증번호 확인 (`email`, `code`) | 불필요 |
| POST | `/api/auth/signup` | 회원가입 (이메일 인증을 마친 뒤 10분 안에 가능) | 불필요 |
| POST | `/api/auth/password-reset/send-code` | 재설정 인증번호 발송 (`email`, 가입 여부와 상관없이 항상 같은 성공 응답) | 불필요 |
| POST | `/api/auth/password-reset/verify-code` | 재설정 인증번호 확인 (`email`, `code`), 맞으면 일회용 `resetToken` 응답 | 불필요 |
| POST | `/api/auth/password-reset` | 비밀번호 재설정 (`email`, `resetToken`, `newPassword`) | 불필요 |
| POST | `/api/auth/login` | 로그인 (JWT 액세스 토큰 발급) | 불필요 |
| GET | `/api/users/me` | 내 정보 조회 (로그인 상태 확인) | 필요 |
| DELETE | `/api/account` | 회원 탈퇴 (`password` 재확인, 계정과 찜, 알림 기록을 삭제하며 되돌릴 수 없음) | 필요 |
| GET | `/api/games/{itadId}/detail` | 현재가, 역대 최저가, 가격 이력, 스토어 구매 링크 | 불필요 |
| GET | `/api/games/deals?offset=&limit=&sort=&tag=&keyword=&onSale=` | 게임 목록 (정렬 인기/최신/할인율/가격, 장르, 제목 검색, 할인 중만 보기) | 불필요 |
| GET | `/api/watchlist` | 내 찜 목록 | 필요 |
| POST | `/api/watchlist` | 찜하기 (`itadId`, `targetPrice`) | 필요 |
| PUT | `/api/watchlist/{watchlistId}` | 목표가 수정 | 필요 |
| DELETE | `/api/watchlist/{watchlistId}` | 찜 삭제 | 필요 |

오류 응답은 모두 `{"message": "..."}` 형태로 통일함.

| 상태 | 의미 |
|---|---|
| 400 | 입력 오류 (검증 실패, 형식 오류), 인증번호가 틀림 또는 만료, 이메일 인증을 마치지 않고 가입 |
| 401 | 로그인 필요, 로그인 실패, 토큰 만료 |
| 403 | 권한 없음 (남의 찜 접근 등) |
| 404 | 대상 없음 |
| 409 | 중복 (이미 가입한 이메일, 이미 찜한 게임) |
| 429 | 너무 잦은 요청 (인증번호를 30초 안에 다시 요청, 인증번호를 5번 틀려 10분간 잠김) |
| 502 | 외부 서비스(ITAD, 메일 서버) 장애 |

## 아키텍처

### 패키지 구조

백엔드(`backend/src/main/java`)는 기능(도메인)별로 패키지를 나누고, 각 패키지 안을 계층(controller, service, repository, entity, dto)별로 다시 나눔. 계층 폴더는 그 패키지에 실제로 있는 것만 만듦.

```
com.dymun.pricealert
├─ auth            가입, 로그인, 비밀번호 재설정, 가입 전 인증번호 발송/확인 API (controller, service, dto)
├─ email           이메일 발송(EmailService)과 이메일 인증번호 규칙(EmailVerificationService)
├─ user            사용자 정보 (controller, service, repository, entity, dto, security)
├─ account         회원 탈퇴: user, watchlist, notification을 함께 다루는 조율 담당
├─ game            게임 조회 (controller, service, repository, entity, dto)
├─ watchlist       찜 (controller, service, repository, entity, dto)
├─ notification    알림 기록과 발송 (service, repository, entity, sender, scheduler)
├─ pricecheck      가격 확인 배치 (service, scheduler)
├─ external
│   └─ itad        ITAD 클라이언트와 응답 DTO
└─ global
    ├─ config      보안, ITAD 클라이언트 등 설정
    ├─ exception   예외 처리와 공통 예외
    ├─ security    JWT 발급과 인증 필터
    ├─ util        공통 유틸 (이메일 정규화)
    └─ validation  공통 검증 어노테이션 (@ValidEmail)
```

패키지 간 의존은 한 방향이고 순환이 없음.

```
account      → user, watchlist, notification
auth         → user, email
watchlist    → game, user, notification
notification → game, user, email
pricecheck   → watchlist, notification, external
game         → external
user, email, external → global만 사용
global       → (도메인을 참조하지 않음)
```

### 설계 규칙

- **계층**: Controller → Service → Repository. Controller는 서비스 메서드를 한 줄로 호출하고 응답 DTO만 반환하며, 엔티티는 Controller 밖으로 나가지 않음.
- **의존 방향**: `global`은 어떤 기능 패키지도 import하지 않고, `external`은 `global`만 앎. JWT 필터는 `user`를 직접 쓰지 않고 `global`의 `AuthenticatedUserLoader` 인터페이스만 보며, `user`의 `CustomUserDetailsService`가 이를 구현함(의존 역전).
- **알림 채널**: 알림 발송은 `notification`의 `Notifier` 인터페이스를 `EmailNotifier`가 구현하는 구조라, 채널(카카오톡, 문자 등)이 늘어도 발송하는 쪽 코드는 바뀌지 않음. 실제 메일 전송은 `email`의 `EmailService`가 맡아서 인증번호와 가격 알림이 함께 씀.
- **엔티티 책임**: 엔티티는 세터 대신 자기 필드만 바꾸는 메서드(`markSent()`, `changeTargetPrice()` 등)를 가짐. 여러 대상에 걸친 업무 흐름은 Service가 맡음.
- **트랜잭션**: 외부 호출(ITAD, 메일)은 트랜잭션 밖에서 하고, DB에 쓰는 구간만 짧은 트랜잭션으로 처리함.
- **트랜잭션이 필요한 코드는 별도 클래스로 분리**: 외부 호출이 섞인 흐름은 Service(외부 호출, 순서 담당)와 Processor(DB 저장, `@Transactional`)로 나눔. 같은 클래스 안에서 `@Transactional` 메서드를 부르면 트랜잭션이 적용되지 않기 때문임.
- **식별자**: 외부에 노출하는 게임 식별자는 ITAD 게임 ID(`itadId`) 하나이고, DB의 숫자 id는 테이블 연결에만 씀.

### 처리 흐름

```
[30분마다] PriceCheckScheduler
  └ PriceCheckService
      ├ 찜 목록 조회, 게임 ID 중복 제거
      ├ ITAD에 가격 일괄 조회 (200개씩, 429 응답 시 대기 후 재시도)
      └ 찜 한 건씩 PriceCheckProcessor (건마다 별도 트랜잭션)
          ├ 현재가, 정가, 구매 링크와 확인 시각 기록
          └ 목표가 이하로 새로 떨어졌으면 알림을 PENDING으로 기록 (구매 링크도 함께 저장해 메일 본문에 넣음)

[5분마다] NotificationScheduler
  └ NotificationSender
      └ PENDING 알림을 한 건씩 처리
          ├ 발송 직전에 최신 상태를 다시 조회해서, 취소(CANCELED)됐으면 건너뜀
          ├ 성공 → SENT
          └ 실패 → PENDING 유지, 실패 횟수와 오류 메시지 기록 (5번 실패하면 FAILED)

[인증번호 받기] POST /api/auth/send-code → AuthService.sendSignupCode → EmailVerificationService.sendCode
  ├ (AuthService) 이미 가입된 이메일이면 409 (메일을 보내지 않음)
  ├ 인증이 잠겨 있으면 429 (새 번호를 받으면 틀린 횟수가 초기화되어 잠금이 무의미해지므로 함께 막음)
  ├ 마지막 발송 후 30초가 안 지났으면 429
  ├ 6자리 번호를 만들어 email_verification에 저장 (이메일당 한 행, 다시 받으면 같은 행을 새 번호로 갱신)
  └ 저장이 끝난 뒤에 메일 발송 (실패하면 502)

[번호 확인] POST /api/auth/verify-code → EmailVerificationService.verifyCode
  ├ 요청 기록이 없으면 400, 잠겨 있으면 429(남은 시간 안내), 5분이 지났으면 400
  ├ 번호가 틀리면 틀린 횟수를 저장한 뒤 400 (남은 시도 횟수를 안내). 5번째로 틀리면 10분간 잠금(잠금 시간이 번호 유효 시간 5분보다 길어서, 잠금이 풀릴 때 예전 번호는 이미 만료되어 있음)
  └ 맞으면 인증 시각을 기록

[회원가입] POST /api/auth/signup → AuthService.signUp
  ├ 인증 시각이 10분 안인지 확인 (아니면 400)
  ├ 중복 확인 → 비밀번호 암호화 → 저장
  └ 저장이 성공한 뒤에만 인증 기록 삭제 (가입이 실패하면 인증은 남겨서 다시 시도할 수 있음)

[재설정 인증번호 받기] POST /api/auth/password-reset/send-code → AuthService.sendPasswordResetCode
  ├ 가입되지 않은 이메일이면 아무것도 하지 않고 성공 응답 (메일 안 보냄)
  └ 가입된 이메일이면 sendCode(PASSWORD_RESET). 간격 제한이나 잠김(429)도 삼켜서 항상 같은 응답

[재설정 번호 확인] POST /api/auth/password-reset/verify-code → EmailVerificationService.verifyCodeAndIssueToken
  ├ 기록 없음, 만료, 번호 틀림은 모두 같은 문구의 400 (틀린 횟수는 저장, 5번이면 10분 잠금 429)
  └ 맞으면 인증 시각을 기록하고 무작위 64자리 토큰을 발급해 응답으로 돌려줌 (화면은 메모리에만 보관)

[비밀번호 재설정] POST /api/auth/password-reset → AuthService.resetPassword
  ├ 인증 후 10분 안이고 토큰이 일치하는지 확인 (시간이 일정한 비교, 아니면 400) → 맞으면 인증 기록 삭제
  └ 새 비밀번호를 암호화해서 저장 (인증을 먼저 지우므로 변경이 실패해도 그 인증은 재사용할 수 없음)

[회원 탈퇴] DELETE /api/account → AccountService.deleteAccount (한 트랜잭션)
  ├ 비밀번호를 다시 확인 (틀리면 400: 401은 프론트가 로그인 만료로 해석해 로그인 화면으로 보내기 때문)
  ├ 이메일 인증 기록 → 찜 → 알림 기록 → 사용자 순으로 삭제
  └ 가격 확인 배치가 찜을 먼저 잠갔다면 찜 삭제 단계에서 기다린 뒤 배치가 생성한 알림까지 삭제함

[찜 삭제 / 목표가 수정] WatchlistService (한 트랜잭션)
  ├ 그 사용자의 그 게임의 PENDING 알림을 CANCELED로 변경 (SENT, FAILED는 이력이라 그대로)
  └ 목표가 수정이면 isBelowTarget도 초기화 → 새 알림은 다음 가격 확인 때 새 목표가 기준으로 다시 판단
```

주기는 `application.properties`의 `pricecheck.cron`, `notification.cron`으로 바꿀 수 있음.

## 설계 결정

| 결정 | 문제 | 선택 | 포기한 것 / 한계 |
|---|---|---|---|
| **알림을 먼저 기록하고 나중에 발송** | 한 트랜잭션에서 메일을 보내면, 발송 후 커밋이 실패했을 때 메일은 나갔는데 DB는 취소되어 같은 메일이 또 나감 | 알림을 PENDING으로 먼저 확정하고(아웃박스 패턴), 별도 스케줄러가 발송 | 첫 발송이 최대 5분 늦음. 발송 직후 상태 기록 전에 서버가 죽으면 드물게 중복 |
| **찜 한 건씩 트랜잭션** | 전체를 한 트랜잭션으로 묶으면 한 건의 실패가 모든 변경을 되돌림 | 건마다 `PriceCheckProcessor`로 처리하고 실패 건수를 집계 | 건마다 트랜잭션 비용 |
| **외부 호출은 트랜잭션 밖** | 새 게임을 찜할 때 ITAD 응답을 기다리는 동안 DB 연결을 잡게 됨 | 게임 준비(외부 호출)와 저장(새 게임과 찜을 한 트랜잭션)을 분리 | 구조가 한 단계 늘어남 |
| **게임은 찜할 때만 저장** | 게임을 조회할 때마다 DB에 저장하면, 로그인하지 않은 사용자의 조회만으로도 찜하지 않는 게임이 계속 쌓임 | 조회는 `itadId`로 ITAD에서 직접 하고(이미 저장된 게임은 DB의 제목과 이미지 사용), 저장은 로그인한 사용자가 찜하는 순간에만 함. 이때 제목과 이미지는 클라이언트 값이 아니라 서버가 ITAD로 확인한 값을 저장 | 처음 보는 게임의 상세조회는 ITAD 호출이 한 번 더 필요 |
| **스팀 가격만 사용** | 가격 조회 응답에 다른 스토어 가격이 섞여 옴 | 요청에 스토어 필터(`shops=61`)를 넣고 응답에서도 스토어 ID로 한 번 더 걸러냄 | 스팀에서 안 파는 게임은 가격이 비어 있음 |
| **외부 장애 대응** | ITAD가 느리거나 죽으면 요청이 매달리고 500으로 보임 | 타임아웃(연결 3초, 응답 10초)과 502 응답, API 키는 URL이 아닌 헤더로 전달 | 429 재시도 대기가 사용자 요청에서도 일어날 수 있음 |
| **조회 API는 서버 메모리에 캐시** | 상세조회와 할인 목록은 로그인 없이 누구나 같은 결과를 보는데, 요청마다 ITAD를 부르면 호출이 낭비되고 429 제한에 걸리기 쉬우며 ITAD가 느리면 그대로 느려짐 | `@Cacheable`과 Caffeine으로 5분간 저장(상세 1000개, 목록 100개까지). ITAD 오류는 캐시하지 않음. 가격 알림 판단은 캐시를 거치지 않고 ITAD를 직접 조회함 | 화면 가격이 최대 5분 늦음. 서버가 여러 대면 서버마다 캐시가 따로임 |
| **JWT 인증(액세스 토큰만)** | 세션 쿠키는 브라우저가 자동으로 붙여서 CSRF 방어가 필요하고, 서버가 로그인 상태를 기억해서 서버를 늘리면 세션 공유가 필요함 | 로그인 시 JWT(30분)를 발급하고 `Authorization: Bearer` 헤더로 인증하며, 서버는 세션을 만들지 않음. 헤더는 브라우저가 자동으로 붙이지 않아 CSRF 대상이 아니므로 CSRF 보호를 끔. 로그아웃은 프론트가 토큰을 지우고, 새로고침하면 `/api/users/me`로 로그인 상태를 복구함 | 토큰을 localStorage에 저장하므로 XSS에 노출될 수 있음. 발급한 토큰은 서버가 즉시 무효화하지 못해 만료(30분)까지 유효함(단, 비밀번호를 바꾸면 그 전에 발급된 토큰은 거절) |
| **대기 알림 취소와 발송 직전 재확인** | 알림을 먼저 기록하고 나중에 보내는 구조라, 그 사이에 찜을 삭제하거나 목표가를 바꾸면 사용자가 원하지 않는 메일이 나가거나, 삭제 후 다시 찜했을 때 같은 메일이 두 번 감 | 찜 삭제와 목표가 수정 때 보내지 않은 알림(PENDING)을 CANCELED로 바꾸고, 목표가 수정이면 `isBelowTarget`도 초기화해 새 목표가 기준으로 다시 판단함. 같은 값으로 저장하면 아무것도 하지 않음. 발송 배치는 목록을 읽은 뒤 취소됐을 수 있어서 한 건씩 보내기 직전에 상태를 다시 조회하고, 상태 변경 규칙(`cancel`, `markSent`, `recordFailure`)은 엔티티가 PENDING일 때만 허용함 | 목표가를 수정하면 새 알림은 다음 가격 확인 때 만들어져서 그만큼 늦음. 재확인과 실제 발송 사이의 아주 짧은 틈에는 취소된 알림이 발송될 수 있음 |
| **민감정보 값을 코드와 이미지 밖에 둠** | `application.properties`에 비밀을 적으면 JAR과 Docker 이미지에 같이 들어가서, 이미지를 서버로 옮기거나 공유할 때 비밀이 새어 나감 | 설정 파일에는 `${환경변수}` 자리표시자만 두고, Docker는 `.env`를 읽은 Compose가 환경변수로 주입하고 로컬 개발은 `backend/config/`의 파일(JAR에 포함되지 않음)로 넣음. 이미지는 Docker 안에서 빌드하고 `.dockerignore`로 `config/`를 제외하며, 빌드한 JAR과 이미지 안을 열어 비밀이 없는 것을 확인함 | 같은 값을 `.env`와 `config/`에 두 번 적어야 함 |
| **Docker Compose와 Nginx 리버스 프록시** | 개발 중에는 화면(Vite, 5173번 포트)과 API(백엔드, 8080번 포트)의 출처가 달라서 브라우저가 요청을 막기 때문에 CORS 설정이 필요했고, 개발용 서버(Vite)는 배포에 쓸 수 없음 | React를 빌드한 정적 파일을 Nginx가 주고 `/api`는 백엔드로 넘겨서 한 주소로 통일함(CORS 불필요). 이미지는 빌드 단계와 실행 단계를 나눠서(멀티 스테이지) 소스와 빌드 도구가 최종 이미지에 남지 않게 함. 백엔드와 DB는 외부에 포트를 열지 않음 | 서버 한 대 기준 구성이라 무중단 배포나 수평 확장은 다루지 않음 |
| **HTTPS는 Caddy가 맡고, 프록시 뒤에서도 원래 주소를 알게 함** | 비밀번호와 토큰이 오가는 서비스인데 HTTP면 암호화되지 않음. 그런데 Caddy가 TLS를 끝내고 Nginx와 백엔드에는 평문 HTTP로 넘기니, 백엔드는 요청을 http로 보고 브라우저의 `Origin`(https)과 달라 로그인 같은 POST가 "Invalid CORS request"(403)로 거부됨 | 인증서 발급과 갱신을 자동으로 하는 Caddy를 Nginx 앞에 둠. Nginx가 `X-Forwarded-Proto`, `X-Forwarded-For`를 그대로 넘기고, 백엔드는 `server.forward-headers-strategy=framework`로 그 헤더를 믿어 원래 주소(https)를 알게 함. curl로 `Origin` 헤더 유무에 따라 응답이 갈리는 것을 확인해 원인을 찾음 | 무료 서브도메인(DuckDNS)이라 신뢰도가 낮은 도메인으로 분류될 수 있음. 서버 한 대 기준 구성 |
| **오류 응답 통일** | 컨트롤러, 스프링 표준 예외, 보안 필터가 각자 다른 응답을 냄 | 모든 오류를 `{"message": ...}`로 통일하고 보안 필터 단계도 직접 JSON으로 응답 | 표준 ProblemDetail 형식은 쓰지 않음 |
| **가입 전 이메일 인증(6자리 번호)** | 알림 메일을 자동으로 보내는 서비스라서, 인증이 없으면 남의 이메일로 가입해 그 사람에게 알림 메일을 계속 보내게 할 수 있고, 발송 한도와 스팸 신고가 내 발송 계정에 쌓임 | 가입 화면 안에서 메일로 받은 번호를 확인해야 가입되게 함. 링크 방식은 다른 탭으로 넘어가 입력 중인 폼을 이어 가기 어려워 번호 방식을 택함. 번호는 5분 유효, 5번까지만 틀릴 수 있음(번호가 100만 가지뿐이라 횟수 제한이 없으면 대입으로 뚫림). 5번을 넘기면 그 이메일은 10분간 잠그고, 잠긴 동안은 새 번호 받기도 막음(새 번호로 횟수가 초기화되면 잠금이 의미가 없어서). 다시 받기는 30초 간격. 인증은 이메일당 한 행으로 저장하고 가입이 성공하면 삭제. 화면의 버튼 제한은 API를 직접 호출하면 우회되므로 서버가 가입 때 인증 여부를 다시 확인함 | 인증 한 번에 메일이 한 통 나감. 아래 알려진 한계 참조 |
| **재설정은 인증 후 일회용 토큰으로 연결** | 번호 확인과 비밀번호 변경이 다른 요청이라서, "이 이메일이 인증됐다"만 확인하면 이메일 주소만 아는 사람이 주인이 인증한 틈에 먼저 새 비밀번호를 설정해 계정을 가로챌 수 있음 (가입과 달리 피해가 큼) | 번호를 맞힌 사람에게만 무작위 64자리 토큰을 주고, 재설정 요청에 이메일과 토큰이 모두 맞아야 통과시킴. 토큰은 인증 후 10분 안에만 유효하고 쓰면 기록을 지워 재사용할 수 없음. 가입 여부가 드러나지 않게 발송 응답과 실패 문구를 통일함. 비밀번호를 바꾸면 변경 시각(`users.password_changed_at`)을 기록하고, JWT 필터가 그 시각보다 먼저 발급된 토큰을 거절해서 재설정 전에 탈취된 로그인 토큰으로는 더 이상 접근하지 못함(토큰의 발급 시각이 초 단위라 변경과 같은 초에 새로 받은 토큰은 통과시킴). 번호와 새 비밀번호를 한 번에 제출하는 방식(구현이 단순)보다 가입과 같은 단계형 화면을 택함 | 토큰 발급과 확인 코드가 늘어남. 가입은 피해가 제한적이라 토큰 없이 이메일 인증 여부만 확인함(아래 한계 참조) |
| **인증번호는 평문으로 저장** | 비밀번호처럼 해시하는 것이 기본처럼 보이지만, 5분 유효한 숫자 6자리는 해시해도 오프라인 대입으로 바로 풀려서 보호 효과가 거의 없음 | 실제 방어를 짧은 유효 시간과 틀린 횟수 제한이 맡게 하고 번호는 그대로 저장 | DB가 유출되면 유효 시간 안의 번호가 보임 |
| **틀린 횟수는 예외를 던지기 전에 저장** | 인증 서비스 메서드 전체에 `@Transactional`을 붙이면, 번호가 틀려 예외가 날 때 트랜잭션이 취소되어 틀린 횟수가 늘지 않아 5번 제한이 무력해짐 | 서비스에는 트랜잭션을 걸지 않고 저장(`save`)마다 짧은 트랜잭션으로 확정한 뒤 예외를 던짐. 메일도 번호를 DB에 확정한 뒤에 보냄 | 같은 이메일로 동시에 여러 번 확인하면 틀린 횟수가 조금 어긋날 수 있음(잠금 없음) |
| **중복 확인을 인증번호 받기에 합침** | 중복 확인 버튼과 인증번호 받기 버튼이 따로 있으면 단계가 늘고, 이미 가입된 주소에 인증 메일이 나가거나 번호를 입력한 뒤에야 가입된 걸 알게 됨 | "인증번호 받기"를 누르면 서버가 형식, 중복을 확인하고 통과해야 메일을 보냄. 별도 중복 확인 API는 없앰 | 인증 전에도 누구든 이메일을 넣어 보면 가입 여부를 알 수 있음(계정 존재 노출). 더 엄격한 서비스는 인증 후에 알려 줌 |
| **비밀번호 정책: 8~64자, 영문·숫자·특수문자, ASCII만** | BCrypt는 입력의 앞 72바이트만 반영해서, 길거나 한글(글자당 3바이트)이 섞인 비밀번호는 뒷부분이 잘려 같은 비밀번호로 취급됨 | 공백 없는 ASCII로 제한해서 최대 64자 = 64바이트가 되게 함. 로그인은 형식을 검사하지 않고 입력 여부만 봐서, 정책 도입 전에 가입한 사용자도 로그인할 수 있고 정책이 로그인 오류로 드러나지 않음 | 한글 비밀번호는 쓸 수 없음 |
| **같은 검증 규칙을 화면에도 둠** | 입력칸을 벗어나는 순간 바로 안내하려면 서버에 물어보지 않고 화면이 판단해야 함 | 비밀번호, 이메일 규칙을 `frontend/src/auth/validation.ts`에 두고 서버 규칙과 맞춤. 서버가 최종 판단하며, 서버 쪽 이메일 규칙은 `@ValidEmail` 한 곳에 모아 가입, 인증번호 발송, 확인이 같은 규칙을 쓰게 함 | 규칙이 바뀌면 서버와 `validation.ts`를 같이 고쳐야 함 |
| **도메인별 패키지 + 계층 폴더, 순환 의존 제거** | 처음에는 가입 코드가 `user`에, 인증번호 코드가 `emailverification`에 있어서 두 패키지가 서로를 호출했고, 탈퇴 코드가 `user`에서 찜과 알림 저장소를 쓰면서 `user ↔ watchlist`, `user ↔ notification`도 서로를 참조했으며, JWT 필터(`global`)가 `user`를 알아서 `global ↔ user`도 순환이었음 | 가입과 로그인은 `auth`, 인증번호와 메일 전송은 `email`, 탈퇴는 `account`로 나눠서 `auth → user, email`, `account → user, watchlist, notification`의 한 방향만 남김. 가입 여부 확인은 `email`이 아닌 쓰는 쪽(`AuthService`)이 하고, JWT 필터는 `global`의 인터페이스만 보게 해서 의존을 뒤집음. 모든 변경은 동작을 바꾸지 않는 이동으로 하고 테스트로 확인함 | `AccountService`가 세 저장소를 직접 호출함(삭제 순서와 한 트랜잭션이 핵심이라 단순하게 함). 각 도메인에 삭제 규칙이 생기면 각 서비스에 위임하도록 바꿔야 함 |
| **PostgreSQL 선택** | 관계형 DB 중 무엇을 쓸지 | 실무에서 써 본 DB라 익숙하고, ITAD의 게임 ID가 UUID 형식이라 UUID 타입을 기본으로 지원하는 점이 맞았음. 이 규모에서는 MySQL로도 충분했을 것이고, Docker로 직접 띄워 운영해 본 경험을 얻는 쪽에 의미를 둠 | 국내 커머스 쪽에서는 MySQL이 더 흔함 |

## ERD

![ERD](docs/erd.png)

가입 전 이메일 인증 기록은 `users`와 연결하지 않고(가입 전이라 사용자 행이 없음) 이메일 문자열로만 찾는 독립 테이블로 둠. 그래서 위 ERD에서도 다른 테이블과 선으로 연결되지 않음.

| `email_verification` 컬럼 | 설명 |
|---|---|
| `id` | 기본 키 |
| `email` | 정규화한 이메일 (공백 제거, 소문자). `purpose`와 함께 유일 (이메일 하나에 용도별로 한 행) |
| `purpose` | 용도 (`SIGNUP` 가입, `PASSWORD_RESET` 비밀번호 재설정) |
| `code` | 6자리 인증번호 (문자열, 앞이 0일 수 있음) |
| `expires_at` | 번호 유효 마감 시각 (발송 후 5분) |
| `attempt_count` | 번호를 틀린 횟수 (5번이면 잠김) |
| `locked_until` | 틀린 횟수 초과로 인증이 막힌 마감 시각 (비어 있으면 잠기지 않음, 잠긴 시각부터 10분) |
| `last_sent_at` | 마지막 발송 시각 (다시 받기 간격 제한에 사용) |
| `verified_at` | 번호 확인을 마친 시각 (비어 있으면 인증 전) |
| `proof_token` | 재설정에서 번호 확인 때 발급한 일회용 토큰 (가입은 사용하지 않아 비어 있음) |

`docs/erd.png`를 만든 뒤에 추가한 컬럼은 다음과 같음.

| 테이블 | 컬럼 | 설명 |
|---|---|---|
| `watchlist` | `deal_url` | 마지막으로 확인한 스토어 구매 링크 (찜 목록의 스토어 버튼) |
| `users` | `password_changed_at` | 비밀번호를 마지막으로 바꾼 시각 (이보다 먼저 발급된 로그인 토큰은 거절, 바꾼 적이 없으면 비어 있음) |

그림에 있는 `watchlist.regular_price`는 가격 확인 배치(또는 찜하는 순간)가 저장한 스팀 정가로 목표가 슬라이더의 기준이고, `notifications.deal_url`은 알림을 기록할 때 저장한 스토어 구매 링크로 메일 본문에 넣음.

## 알려진 한계

- **토큰 저장과 무효화**: 액세스 토큰만 쓰고 localStorage에 저장하므로 XSS가 있으면 토큰이 탈취될 수 있고, 발급한 토큰을 즉시 무효화할 수 없음. 개선하려면 짧은 액세스 토큰과 HttpOnly 쿠키의 리프레시 토큰을 함께 쓰는 방식이 필요함.
- **서버 한 대 전제**: 서버를 늘리면 스케줄러가 서버마다 실행되어 알림이 중복 발송될 수 있고, 캐시도 서버마다 따로임. 스케줄러 잠금과 Redis 같은 공유 저장소가 필요함. 인증은 JWT라 서버 간 세션 공유는 필요 없음.
- **목표가 수정 후 새 알림 지연**: 알림은 가격 확인 배치만 만들기 때문에, 목표가를 바꾸면 새 알림은 다음 가격 확인 때(기본 30분 주기) 만들어짐.
- **취소 처리의 틈**: 발송 직전에 상태를 다시 확인하지만, 그 확인과 실제 메일 발송 사이의 아주 짧은 틈에 취소되면 취소된 알림이 나갈 수 있음. 완전히 막으려면 발송 전에 상태를 선점하는 방식이 필요함.
- **스키마 변경이 수동**: `ddl-auto`와 수동 SQL에 의존하고 있음. 운영 단계에서는 Flyway 같은 마이그레이션 도구가 필요함.
- **가입 여부가 인증 전에 드러남**: 인증번호 받기 단계에서 "이미 가입된 이메일입니다"라고 알려 주므로, 누구든 이메일을 넣어 보면 이 서비스의 가입 여부를 알 수 있음. 인증번호 확인 뒤에 알려 주는 방식이 더 엄격하지만 사용자가 번호까지 입력하고 나서야 알게 되어, 사용성을 택함.
- **가입은 인증한 사람을 구분하지 않음**: 서버는 "이 이메일이 최근에 인증됐는가"만 보고 누가 인증했는지는 보지 않음. 인증만 하고 가입하지 않은 사이에, 그 이메일을 아는 사람이 화면을 거치지 않고 가입 API를 직접 호출하면 가입될 수 있음. 그래서 인증 유효 시간을 10분으로 줄였고, 근본적으로는 재설정처럼 인증 성공 때 무작위 토큰을 발급해 가입 요청에 함께 보내게 하는 방식이 필요함. 가입은 남의 계정을 빼앗는 것이 아니라서 피해가 제한적이라고 보고 단순하게 둠(재설정은 토큰 적용).
- **남이 일부러 틀려서 인증을 막을 수 있음**: 잠금이 이메일 단위라서, 다른 사람이 그 이메일로 번호를 일부러 5번 틀리면 정작 주인이 10분간 인증하지 못함. 가입 전 단계라 피해는 10분 지연이지만, 요청하는 쪽(IP) 기준 제한이 함께 있어야 줄일 수 있음.
- **인증번호 요청 제한이 이메일 단위뿐**: 같은 이메일은 30초에 한 번이지만, 요청하는 쪽(IP) 기준 제한은 없음. 여러 이메일에 반복 요청하거나 남의 이메일에 30초마다 인증 메일을 보낼 수 있음. IP별 횟수 제한이 필요함.
- **재설정 응답으로 잠김이 드러남**: 가입 여부를 숨기려고 발송은 항상 성공으로 응답하지만, 번호 확인 단계에서 틀린 횟수가 잠김(429)에 이르면 그 이메일에 재설정 기록이 있다는 사실이 일부 드러남.
- **인증 기록 정리 없음**: 인증번호만 받고 가입하지 않았거나 재설정을 끝내지 않은 기록은 남음(가입이나 재설정이 끝나면 지움). 오래된 행을 주기적으로 지우는 작업이 필요함.
- **메일이 스팸으로 분류될 수 있음**: 네이버 SMTP 계정으로 발송해서, Gmail 같은 다른 메일 서비스에서 스팸함으로 갈 수 있음. 전용 발송 도메인과 SPF, DKIM 설정이 필요함.
- **아직 없는 계정 기능**: 약관과 개인정보 수집 동의, 로그인 실패 횟수 제한은 아직 없음.
- **알림 채널이 하나**: `Notifier` 구현체가 이메일뿐이라 `NotificationSender`에 하나가 자동으로 주입됨. 카카오톡 같은 채널을 추가하면 구현체가 둘이 되어, 여러 채널에 보내거나 사용자별로 고르는 방식(`List<Notifier>` 등)을 정해야 함.
- **무료 서브도메인**: 도메인이 DuckDNS 무료 서브도메인이라 브라우저나 보안 제품이 신뢰도가 낮은 도메인으로 보고 경고할 수 있음. 개인 도메인을 사서 쓰는 것이 필요함.
- **배포가 수동**: 서버에서 `git pull`과 `docker compose up -d --build`를 직접 실행함. CI/CD(GitHub Actions)는 아직 없음.
- **구매 링크는 저장된 값**: 찜 목록과 알림의 구매 링크는 가격을 확인한 시점의 ITAD 링크를 저장해 쓰므로, 다음 확인 전에는 낡았을 수 있음.
- **ITAD 검색은 영어 제목 기준**: 한글 제목으로는 검색되지 않음.
- **가격 기록 범위**: ITAD가 보유한 기록 기준이라, SteamDB 같은 다른 출처와 역대 최저가가 다를 수 있음.
- **테스트 범위**: 알림 상태 규칙, 발송 흐름(발송 직전 취소 포함), 찜 삭제와 목표가 수정 시 알림 취소, 목표가 판단 로직, 비밀번호와 이메일 검증 규칙, 이메일 인증(만료, 5번 제한, 재발송 간격, 가입 연동)은 단위 테스트가 있고, 나머지는 Swagger로 확인함. 인증의 시간 규칙은 엔티티가 현재 시각을 직접 읽지 않고 바깥에서 받게 해서, 기다리지 않고 시각을 정해 넘겨 확인함. 프론트엔드 자동 테스트와 컨트롤러, DB 통합 테스트는 없음.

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

- **회원가입 / 로그인**: 이메일 기반, 로그인하면 JWT 액세스 토큰(30분)을 발급하고 이후 요청은 `Authorization: Bearer` 헤더로 인증함. 비밀번호는 BCrypt로 암호화하고, 입력은 Bean Validation으로 검증함.
- **게임 검색 / 상세조회**: 제목으로 검색(ITAD 검색은 영어 제목 기준)하고, 상세에서 현재가, 역대 최저가(전체/1년/3개월), 최근 3개월 가격 추이를 보여줌. 상세조회와 할인 목록은 5분간 캐시함.
- **찜하기**: 목표가와 함께 찜하고, 목표가 수정과 찜 삭제가 가능함. 이미 찜한 게임이면 409를 응답함. 목표가를 수정하거나 찜을 삭제하면 아직 보내지 않은 알림은 취소함.
- **가격 확인**: 30분마다 찜 목록 전체의 현재가를 일괄 조회하고, 목표가 이하로 새로 떨어진 순간에만 알림을 기록함.
- **알림 발송**: 기록된 알림을 5분마다 이메일로 발송하고, 실패하면 재시도함. 5번 실패하면 FAILED 처리함. 발송 직전에 취소 여부를 다시 확인해 취소된 알림은 보내지 않음.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Backend | Java 21, Spring Boot 4.1.2, Spring Data JPA, Spring Security, JWT(jjwt), Bean Validation |
| Frontend | React 19, TypeScript, Vite, React Router, axios, Chart.js |
| DB | PostgreSQL |
| 배포 | Docker, Docker Compose, Nginx |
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
└─ docker-compose.yml    백엔드, 프론트엔드(Nginx), PostgreSQL을 한 번에 실행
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

루트에 `.env` 파일을 만들고 위 표의 필수 값 5개(`DB_PASSWORD`, `ITAD_API_KEY`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `JWT_SECRET`)를 `이름=값` 형태로 적은 뒤 실행함.

```bash
docker compose up --build
```

- 접속: http://localhost (Nginx가 화면을 주고 `/api` 요청은 백엔드로 넘김)
- 컨테이너는 `frontend`(Nginx), `backend`, `db`(PostgreSQL) 세 개이고, 밖으로 열리는 포트는 80번뿐임.
- DB 데이터는 볼륨(`pgdata`)에 저장되어 컨테이너를 지워도 남음.

**로컬에서 개발**

```bash
# PostgreSQL만 Docker로 실행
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
| POST | `/api/auth/signup` | 회원가입 | 불필요 |
| POST | `/api/auth/login` | 로그인 (JWT 액세스 토큰 발급) | 불필요 |
| GET | `/api/users/me` | 내 정보 조회 (로그인 상태 확인) | 필요 |
| GET | `/api/games/search?title=` | 제목으로 게임 검색 | 불필요 |
| GET | `/api/games/{itadId}/detail` | 현재가, 역대 최저가, 가격 이력 | 불필요 |
| GET | `/api/games/deals?offset=&limit=` | 할인 중인 게임 목록 | 불필요 |
| GET | `/api/watchlist` | 내 찜 목록 | 필요 |
| POST | `/api/watchlist` | 찜하기 (`itadId`, `targetPrice`) | 필요 |
| PUT | `/api/watchlist/{watchlistId}` | 목표가 수정 | 필요 |
| DELETE | `/api/watchlist/{watchlistId}` | 찜 삭제 | 필요 |

오류 응답은 모두 `{"message": "..."}` 형태로 통일함.

| 상태 | 의미 |
|---|---|
| 400 | 입력 오류 (검증 실패, 형식 오류) |
| 401 | 로그인 필요, 로그인 실패, 토큰 만료 |
| 403 | 권한 없음 (남의 찜 접근 등) |
| 404 | 대상 없음 |
| 409 | 중복 (이미 가입한 이메일, 이미 찜한 게임) |
| 502 | 외부 서비스(ITAD) 장애 |

## 아키텍처

### 패키지 구조

백엔드(`backend/src/main/java`)는 기능별로 패키지를 나누고, 한 기능의 Controller, Service, Entity, Repository, 요청/응답 DTO를 같은 패키지에 둠.

```
com.dymun.pricealert
├─ game, watchlist, user, notification   기능별 패키지
├─ pricecheck                            가격 확인 배치 (Scheduler, Service, Processor)
├─ external
│   ├─ itad                              ITAD 클라이언트와 응답 DTO
│   └─ email                             이메일 발송 구현체
└─ global
    ├─ config                            보안, ITAD 클라이언트 등 설정
    └─ exception                         예외 처리와 공통 예외
```

### 설계 규칙

- **계층**: Controller → Service → Repository. Controller는 서비스 메서드를 한 줄로 호출하고 응답 DTO만 반환하며, 엔티티는 Controller 밖으로 나가지 않음.
- **의존 방향**: `global`은 어떤 기능 패키지도 import하지 않고, `external`은 `global`만 앎. 알림 발송은 `notification`의 `Notifier` 인터페이스를 `external.email`이 구현하는 구조라, 채널(카카오톡, 문자 등)이 늘어도 발송하는 쪽 코드는 바뀌지 않음.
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
          ├ 현재가와 확인 시각 기록
          └ 목표가 이하로 새로 떨어졌으면 알림을 PENDING으로 기록

[5분마다] NotificationScheduler
  └ NotificationSender
      └ PENDING 알림을 한 건씩 처리
          ├ 발송 직전에 최신 상태를 다시 조회해서, 취소(CANCELED)됐으면 건너뜀
          ├ 성공 → SENT
          └ 실패 → PENDING 유지, 실패 횟수와 오류 메시지 기록 (5번 실패하면 FAILED)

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
| **JWT 인증(액세스 토큰만)** | 세션 쿠키는 브라우저가 자동으로 붙여서 CSRF 방어가 필요하고, 서버가 로그인 상태를 기억해서 서버를 늘리면 세션 공유가 필요함 | 로그인 시 JWT(30분)를 발급하고 `Authorization: Bearer` 헤더로 인증하며, 서버는 세션을 만들지 않음. 헤더는 브라우저가 자동으로 붙이지 않아 CSRF 대상이 아니므로 CSRF 보호를 끔. 로그아웃은 프론트가 토큰을 지우고, 새로고침하면 `/api/users/me`로 로그인 상태를 복구함 | 토큰을 localStorage에 저장하므로 XSS에 노출될 수 있음. 발급한 토큰은 서버가 즉시 무효화하지 못해 만료(30분)까지 유효함 |
| **대기 알림 취소와 발송 직전 재확인** | 알림을 먼저 기록하고 나중에 보내는 구조라, 그 사이에 찜을 삭제하거나 목표가를 바꾸면 사용자가 원하지 않는 메일이 나가거나, 삭제 후 다시 찜했을 때 같은 메일이 두 번 감 | 찜 삭제와 목표가 수정 때 보내지 않은 알림(PENDING)을 CANCELED로 바꾸고, 목표가 수정이면 `isBelowTarget`도 초기화해 새 목표가 기준으로 다시 판단함. 같은 값으로 저장하면 아무것도 하지 않음. 발송 배치는 목록을 읽은 뒤 취소됐을 수 있어서 한 건씩 보내기 직전에 상태를 다시 조회하고, 상태 변경 규칙(`cancel`, `markSent`, `recordFailure`)은 엔티티가 PENDING일 때만 허용함 | 목표가를 수정하면 새 알림은 다음 가격 확인 때 만들어져서 그만큼 늦음. 재확인과 실제 발송 사이의 아주 짧은 틈에는 취소된 알림이 발송될 수 있음 |
| **민감정보 값을 코드와 이미지 밖에 둠** | `application.properties`에 비밀을 적으면 JAR과 Docker 이미지에 같이 들어가서, 이미지를 서버로 옮기거나 공유할 때 비밀이 새어 나감 | 설정 파일에는 `${환경변수}` 자리표시자만 두고, Docker는 `.env`를 읽은 Compose가 환경변수로 주입하고 로컬 개발은 `backend/config/`의 파일(JAR에 포함되지 않음)로 넣음. 이미지는 Docker 안에서 빌드하고 `.dockerignore`로 `config/`를 제외하며, 빌드한 JAR과 이미지 안을 열어 비밀이 없는 것을 확인함 | 같은 값을 `.env`와 `config/`에 두 번 적어야 함 |
| **Docker Compose와 Nginx 리버스 프록시** | 개발 중에는 화면(Vite, 5173번 포트)과 API(백엔드, 8080번 포트)의 출처가 달라서 브라우저가 요청을 막기 때문에 CORS 설정이 필요했고, 개발용 서버(Vite)는 배포에 쓸 수 없음 | React를 빌드한 정적 파일을 Nginx가 주고 `/api`는 백엔드로 넘겨서 한 주소로 통일함(CORS 불필요). 이미지는 빌드 단계와 실행 단계를 나눠서(멀티 스테이지) 소스와 빌드 도구가 최종 이미지에 남지 않게 함. 백엔드와 DB는 외부에 포트를 열지 않음 | 서버 한 대 기준 구성이라 무중단 배포나 수평 확장은 다루지 않음 |
| **오류 응답 통일** | 컨트롤러, 스프링 표준 예외, 보안 필터가 각자 다른 응답을 냄 | 모든 오류를 `{"message": ...}`로 통일하고 보안 필터 단계도 직접 JSON으로 응답 | 표준 ProblemDetail 형식은 쓰지 않음 |

## ERD

![ERD](docs/erd.png)

## 알려진 한계

- **토큰 저장과 무효화**: 액세스 토큰만 쓰고 localStorage에 저장하므로 XSS가 있으면 토큰이 탈취될 수 있고, 발급한 토큰을 즉시 무효화할 수 없음. 개선하려면 짧은 액세스 토큰과 HttpOnly 쿠키의 리프레시 토큰을 함께 쓰는 방식이 필요함.
- **서버 한 대 전제**: 서버를 늘리면 스케줄러가 서버마다 실행되어 알림이 중복 발송될 수 있고, 캐시도 서버마다 따로임. 스케줄러 잠금과 Redis 같은 공유 저장소가 필요함. 인증은 JWT라 서버 간 세션 공유는 필요 없음.
- **목표가 수정 후 새 알림 지연**: 알림은 가격 확인 배치만 만들기 때문에, 목표가를 바꾸면 새 알림은 다음 가격 확인 때(기본 30분 주기) 만들어짐.
- **취소 처리의 틈**: 발송 직전에 상태를 다시 확인하지만, 그 확인과 실제 메일 발송 사이의 아주 짧은 틈에 취소되면 취소된 알림이 나갈 수 있음. 완전히 막으려면 발송 전에 상태를 선점하는 방식이 필요함.
- **시작 직후 일시적인 502 오류**: `docker compose up` 직후 백엔드가 뜨기 전에 요청이 오면, Nginx가 백엔드에 연결하지 못해 502 오류가 남. Compose가 백엔드의 준비 완료(healthcheck)를 기다리지 않아서 생기는 문제이고, 백엔드가 뜬 뒤에는 정상으로 동작함.
- **재시도 간격 고정**: 알림 재시도는 5분 간격이고 지수 백오프는 적용하지 않음.
- **스키마 변경이 수동**: `ddl-auto`와 수동 SQL에 의존하고 있음. 운영 단계에서는 Flyway 같은 마이그레이션 도구가 필요함.
- **ITAD 검색은 영어 제목 기준**: 한글 제목으로는 검색되지 않음.
- **가격 기록 범위**: ITAD가 보유한 기록 기준이라, SteamDB 같은 다른 출처와 역대 최저가가 다를 수 있음.
- **테스트 범위**: 알림 상태 규칙, 발송 흐름(발송 직전 취소 포함), 찜 삭제와 목표가 수정 시 알림 취소, 목표가 판단 로직은 단위 테스트가 있고, 나머지는 Swagger로 확인함.

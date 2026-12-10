# 게임 가격 알림 서비스 (pricealert)

사고 싶은 스팀 게임을 찜하고 목표가를 정해두면, 가격이 그 이하로 떨어졌을 때 이메일로 알려주는 서비스.
[IsThereAnyDeal(ITAD) API](https://docs.isthereanydeal.com/)로 가격을 조회하고, 매시 정각에 찜 목록의 가격을 확인해 알림을 기록하고, 5분마다 보내지 못한 알림을 이메일로 발송.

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
- **찜하기**: 목표가와 함께 찜하고, 목표가 수정과 찜 삭제가 가능함. 이미 찜한 게임이면 409를 응답함.
- **가격 확인**: 매시 정각에 찜 목록 전체의 현재가를 일괄 조회하고, 목표가 이하로 새로 떨어진 순간에만 알림을 기록함.
- **알림 발송**: 기록된 알림을 5분마다 이메일로 발송하고, 실패하면 재시도함. 5번 실패하면 FAILED 처리함.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Backend | Java 21, Spring Boot 4.1.2, Spring Data JPA, Spring Security, JWT(jjwt), Bean Validation |
| Frontend | React 19, TypeScript, Vite, React Router, axios, Chart.js |
| DB | PostgreSQL (Docker) |
| 캐시 | Spring Cache, Caffeine |
| 외부 연동 | IsThereAnyDeal(ITAD) API, 네이버 SMTP |
| API 문서 | springdoc-openapi (Swagger UI) |
| 테스트 | JUnit 5, Mockito, AssertJ |
| 기타 | Lombok, Gradle |

## 시작하기

### 저장소 구조

```
price-alert/
├─ backend/     Spring Boot API 서버 (Gradle)
├─ frontend/    React + TypeScript 웹 화면 (Vite)
└─ docs/        ERD 등 문서
```

### 사전 준비

- JDK 21
- Node.js (프론트엔드 실행용)
- Docker (PostgreSQL 실행용)
- [ITAD API 키](https://docs.isthereanydeal.com/)
- 메일 발송에 쓸 SMTP 계정

### 설정

`backend/src/main/resources/application.properties`에 아래 항목을 설정함.

| 키 | 설명 |
|---|---|
| `spring.datasource.url`, `username`, `password` | DB 접속 정보 |
| `spring.jpa.hibernate.ddl-auto` | 스키마 자동 생성 방식 (현재 `update`) |
| `itad.api.key`, `itad.api.base-url` | ITAD API 키와 주소 |
| `itad.api.connect-timeout`, `read-timeout` | (선택) ITAD 호출 타임아웃, 기본값 3초와 10초 |
| `jwt.secret` | JWT 서명 키 (32바이트 이상의 무작위 문자열, 저장소에 올리지 않음) |
| `jwt.expiration` | (선택) 토큰 유효 시간, 기본값 30분 |
| `spring.mail.*` | 메일 발송 계정 정보 |

### 실행

```bash
# PostgreSQL 실행 (Docker)
docker start pricealert-db

# 백엔드 실행 (http://localhost:8080)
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

서버 실행 후 Swagger UI에서 전체 명세를 확인할 수 있음.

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
[매시 정각] PriceCheckScheduler
  └ PriceCheckService
      ├ 찜 목록 조회, 게임 ID 중복 제거
      ├ ITAD에 가격 일괄 조회 (200개씩, 429 응답 시 대기 후 재시도)
      └ 찜 한 건씩 PriceCheckProcessor (건마다 별도 트랜잭션)
          ├ 현재가와 확인 시각 기록
          └ 목표가 이하로 새로 떨어졌으면 알림을 PENDING으로 기록

[5분마다] NotificationScheduler
  └ NotificationSender
      └ PENDING 알림을 이메일로 발송
          ├ 성공 → SENT
          └ 실패 → PENDING 유지, 실패 횟수와 오류 메시지 기록 (5번 실패하면 FAILED)
```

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
| **오류 응답 통일** | 컨트롤러, 스프링 표준 예외, 보안 필터가 각자 다른 응답을 냄 | 모든 오류를 `{"message": ...}`로 통일하고 보안 필터 단계도 직접 JSON으로 응답 | 표준 ProblemDetail 형식은 쓰지 않음 |

## ERD

![ERD](docs/erd.png)

## 알려진 한계

- **토큰 저장과 무효화**: 액세스 토큰만 쓰고 localStorage에 저장하므로 XSS가 있으면 토큰이 탈취될 수 있고, 발급한 토큰을 즉시 무효화할 수 없음. 개선하려면 짧은 액세스 토큰과 HttpOnly 쿠키의 리프레시 토큰을 함께 쓰는 방식이 필요함.
- **서버 한 대 전제**: 서버를 늘리면 스케줄러가 서버마다 실행되어 알림이 중복 발송될 수 있고, 캐시도 서버마다 따로임. 스케줄러 잠금과 Redis 같은 공유 저장소가 필요함. 인증은 JWT라 서버 간 세션 공유는 필요 없음.
- **재시도 간격 고정**: 알림 재시도는 5분 간격이고 지수 백오프는 적용하지 않음.
- **스키마 변경이 수동**: `ddl-auto`와 수동 SQL에 의존하고 있음. 운영 단계에서는 Flyway 같은 마이그레이션 도구가 필요함.
- **ITAD 검색은 영어 제목 기준**: 한글 제목으로는 검색되지 않음.
- **가격 기록 범위**: ITAD가 보유한 기록 기준이라, SteamDB 같은 다른 출처와 역대 최저가가 다를 수 있음.
- **테스트 범위**: 알림 상태 규칙, 발송 흐름, 목표가 판단 로직은 단위 테스트가 있고, 나머지는 Swagger로 확인함.

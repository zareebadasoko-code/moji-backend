# MOZI 백엔드

노년층을 위한 AI 대화형 복지 추천 서비스 **MOZI**의 Spring Boot API 서버입니다.
2026.03 ~ 06, 캡스톤디자인 프로젝트, 5명 팀

복지 정보는 중앙부처와 지자체, 민간 기관, 서울시에 흩어져 있고 찾으려면 키워드와 조건을 알아야 해서 어르신이 쓰기 어렵습니다. MOZI에서는 말로 물으면 챗봇이 나이와 지역에 맞는 복지를 고르고, 백엔드가 지원 대상과 신청 방법을 함께 보여 줍니다.

<p>
  <img src="https://raw.githubusercontent.com/young77700/young77700/main/projects/images/mozi/screen-02-search.png" width="49%" alt="복지 찾기 화면" />
  <img src="https://raw.githubusercontent.com/young77700/young77700/main/projects/images/mozi/screen-03-detail.png" width="49%" alt="복지 상세 화면" />
</p>

## 역할 분담

| 영역 | 담당 |
|---|---|
| 백엔드 API, DB 설계, 복지 데이터 적재 | 박호영 (이 저장소) |
| AWS 인프라 (VPC, EC2, ALB, ACM, RDS, Amplify) | 박호영 |
| 웹 프론트엔드 | 박호영 ([moji-frontend](https://github.com/zareebadasoko-code/moji-frontend)) |
| RAG 챗봇 서버 (검색, 답변 생성) | 팀원 ([팀 저장소](https://github.com/zareebadasoko/MOZI)) |

**개발 방식**: PRD, ERD, API 명세, 에러 코드 문서를 먼저 쓰고 Phase 단위 기능 브랜치로 구현했습니다. 설계안과 코드 초안 작성에 Claude Code를 활용했고, 설계안 검토와 결정, 테스트와 배포 검증은 직접 했습니다.

## 규모와 기술

- API 16개 (+ 헬스체크), 테이블 12개, 복지 데이터 1,465건 적재 (4개 출처)
- Java 21, Spring Boot 3.5, Spring Security, JWT, Spring Data JPA, MySQL 8, Springdoc(OpenAPI)
- 테스트: JUnit 5, Mockito, MockMvc
- 배포: AWS EC2 (systemd), ALB + ACM, RDS, Amplify. 캡스톤디자인 시연 후 리소스 정리

## 시스템 구성

```mermaid
flowchart LR
  U["사용자"] --> F["React<br>(Amplify)"]
  F -- "HTTPS, JWT" --> ALB["ALB<br>ACM 인증서"]
  subgraph VPC
    ALB --> S["Spring Boot<br>(EC2)"]
    S --> DB[("MySQL 8<br>RDS, 프라이빗 서브넷")]
  end
  S -- "질문 + 사용자 정보" --> C["챗봇 서버<br>(팀원)"]
  C -- "답변 + 추천 복지 ID" --> S
```

- RDS는 인터넷 경로가 없는 라우팅 테이블로 분리하고, 보안 그룹은 EC2에서 오는 3306 연결만 허용
- ALB에서 ACM 인증서로 HTTPS를 처리하고 HTTP 요청은 HTTPS로 리다이렉트

## 주요 설계

### 출처마다 다른 복지 데이터: JPA JOINED 상속
4개 출처는 컬럼이 서로 다른데 검색은 출처 구분 없이 한 번에 해야 합니다.
- SINGLE_TABLE은 출처별 컬럼 대부분이 NULL이 되고, TABLE_PER_CLASS는 전체 검색이 UNION으로 나뉘어 JOINED를 선택 ([ERD_REQUIREMENTS](docs/ERD_REQUIREMENTS.md))
- 공통 컬럼은 `welfare_common`, 출처별 컬럼은 자식 테이블 4개. 지역 조건은 `cb.treat()`로 지자체 컬럼에 적용
- 감수한 비용: 부모 기준 목록 조회도 Hibernate가 자식 테이블 4개를 LEFT JOIN

### 챗봇 연동: 계약서와 실패 응답 먼저
챗봇 서버는 팀원이 같은 기간에 개발해서 [API 계약서](docs/CHATBOT_API_CONTRACT.md)를 먼저 정하고 `ChatbotClient` 인터페이스 뒤에 Mock과 실제 구현을 두었습니다. `mozi.chatbot.mock-enabled` 설정 하나로 바꿉니다.
- 챗봇은 추천 복지 ID만 반환하고, 복지 카드와 북마크 여부는 백엔드가 DB에서 한 번에 조회
- 외부 장애는 원인별로 구분: 타임아웃 504 `CHATBOT_TIMEOUT`, 연결 실패와 5xx 503 `CHATBOT_UNAVAILABLE`, 형식 위반 502 `CHATBOT_INVALID_RESPONSE`
- 타임아웃은 기본 8초, 운영은 챗봇 응답 7~11초에 맞춰 20초

### 인증: JWT + Refresh Token Rotation
- Refresh Token은 원문이 아니라 해시만 DB에 저장
- 재발급 때 기존 토큰을 지우고 새 쌍을 발급해 같은 토큰의 재사용을 차단
- 로그아웃, 비밀번호 변경, 탈퇴 때 해당 사용자의 토큰을 모두 삭제

## API

| 영역 | 엔드포인트 |
|---|---|
| 인증 | `POST /api/auth/signup`, `/login`, `/refresh`, `/logout` |
| 내 정보 | `GET /api/users/me/profile`, `PUT /api/users/me/profile`, `PUT /api/users/me/password`, `DELETE /api/users/me` |
| 복지 | `GET /api/welfares` (검색), `GET /api/welfares/{id}` |
| 북마크 | `GET /api/bookmarks`, `POST /api/bookmarks/{welfareId}`, `DELETE /api/bookmarks/{welfareId}` |
| 분류, 지역 | `GET /api/categories`, `GET /api/regions` |
| 챗봇 | `POST /api/chat` |

자세한 요청과 응답은 [API 명세](docs/API_SPEC.md), 에러 코드는 [ERROR_CODES](docs/ERROR_CODES.md), 실행 중에는 Swagger UI(`/swagger-ui.html`)에서 볼 수 있습니다.

## 실행 방법

**필요한 것**: Java 21, MySQL 8.0

1. DB 만들기
   ```sql
   CREATE DATABASE mozi_dev DEFAULT CHARACTER SET utf8mb4;
   CREATE USER 'mozi'@'localhost' IDENTIFIED BY '<password>';
   GRANT ALL PRIVILEGES ON mozi_dev.* TO 'mozi'@'localhost';
   ```
2. 로컬 설정 파일 만들기 (gitignore 대상)
   ```bash
   cp src/main/resources/application-local.yml.example src/main/resources/application-local.yml
   ```
   DB 계정, JWT secret을 채웁니다. `mozi.seed.enabled: true`면 첫 실행 때 복지 데이터와 시연용 사용자를 적재하고, `mozi.chatbot.mock-enabled: true`면 챗봇 서버 없이 실행됩니다.
3. 실행
   ```bash
   ./gradlew bootRun
   ```
   - API: http://localhost:8080
   - Swagger UI: http://localhost:8080/swagger-ui.html
   - 헬스체크: http://localhost:8080/api/health

## 테스트

```bash
./gradlew test
```

통합 테스트는 `application-local.yml`의 MySQL을 사용합니다.

## 문서

| 문서 | 내용 |
|---|---|
| [PRD](docs/PRD.md) | 제품 명세 |
| [USER_FLOW](docs/USER_FLOW.md) | 사용자 시나리오 |
| [ERD_REQUIREMENTS](docs/ERD_REQUIREMENTS.md) | DB 설계와 상속 전략 결정 |
| [EXECUTION_PLAN](docs/EXECUTION_PLAN.md) | 단계별 실행 계획과 진행 기록 (Phase 0~7) |
| [API_SPEC](docs/API_SPEC.md) | 확정 API 명세 |
| [ERROR_CODES](docs/ERROR_CODES.md) | 에러 코드와 프론트 처리 방식 |
| [CHATBOT_API_CONTRACT](docs/CHATBOT_API_CONTRACT.md) | 챗봇 서버와의 API 계약서 |
| [FRONTEND_INTEGRATION_GUIDE](docs/FRONTEND_INTEGRATION_GUIDE.md) | 프론트엔드 연동 가이드 |
| [CATEGORY_REFERENCE](docs/CATEGORY_REFERENCE.md) | 카테고리 코드 목록 |
| [archive/](docs/archive/) | 초안과 작업 메모 (API 명세 초안, 프로필 재설계 계획 등) |

## 디렉터리 구조

```
src/main/java/com/mozi/backend/
├── domain/      # user, welfare, bookmark, category, region, chat
└── global/      # config, security, exception, common, seed
src/main/resources/
├── application.yml               # 공통 설정 (비밀 정보 없음)
├── application-local.yml.example # 로컬 설정 예시
└── application-mock.yml          # 챗봇 Mock 모드
seed-data/                         # 복지 크롤링 원본 (적재용)
docs/                              # 명세서
```

# [MOZI] 노인 통합 복지 사이트 유저 플로우 (Backend)

## ⚠️ AI(Claude)를 위한 주의사항

이 문서는 비즈니스 요구사항(User Journey)을 설명하기 위한 기획 문서입니다.
프론트엔드 화면 UI에 종속되지 말고, 이 흐름을 구현하기 위한 **API-First 방식의 RESTful API 아키텍처**를 설계하세요.

---

## 📌 시스템 구성도

```mermaid
flowchart LR
    Front[프론트엔드 웹] -->|HTTPS + JWT| Backend[MOZI Backend]
    Backend -->|JPA| DB[(MySQL<br/>WelfareCommon + 4개 자식)]
    Backend -->|REST API| Chatbot[챗봇 서버<br/>LLM + RAG]

    subgraph 시드 데이터
        Bokjiro[복지로<br/>중앙/지자체/민간]
        SeoulPortal[서울복지포털<br/>서울시 데이터]
    end

    Bokjiro -.->|초기 적재| DB
    SeoulPortal -.->|초기 적재 별도 어댑터| DB
```

- **MOZI Backend**: 본 프로젝트
- **챗봇 서버**: 별도 팀 개발 (외부 시스템)
- **DB**: MySQL
  - `User`, `UserProfile`, `Bookmark`
  - `WelfareCommon`(부모) + 4개 자식 (`WelfareCentral`, `WelfareLocal`, `WelfarePrivate`, `WelfareSeoul`)
- **크롤링 데이터**: 시드 스크립트로 DB에 일괄 적재 (실시간 연동 X)
  - 복지로 (3개 출처) + 서울복지포털 (1개 출처) = **4개 출처**
  - 출처별로 데이터 스키마가 달라 별도 어댑터 사용

---

## 📋 사용자 인증 모델

| 사용자 유형 | 가능한 행동 |
|---|---|
| **비로그인 사용자** | 카테고리 기반 복지 조회 (필터링 없음), 복지 상세 조회 |
| **로그인 사용자** | 모든 비로그인 기능 + 프로필 설정 + 챗봇 사용 + 북마크 |

> ⚠️ MVP 단계에서는 **비로그인 흐름을 단순화**하거나, 모두 로그인 필수로 처리해도 무방. 1인 개발 부담 고려해 결정.

---

## 🚀 핵심 유저 플로우

### 1️⃣ 회원가입 / 로그인 (Authentication Flow)

```mermaid
sequenceDiagram
    actor User
    participant FE as 프론트엔드
    participant BE as 백엔드

    User->>FE: 회원가입 폼 작성 (이메일, 비밀번호)
    FE->>BE: POST /api/auth/signup
    BE->>BE: 이메일 중복 검증, 비밀번호 BCrypt 해싱
    BE-->>FE: 201 Created (가입 완료)

    User->>FE: 로그인
    FE->>BE: POST /api/auth/login
    BE->>BE: 비밀번호 검증
    BE-->>FE: 200 OK + JWT 토큰
    FE->>FE: JWT 저장 (localStorage 등)
```

**예외 흐름:**
- 이메일 중복 → 409 + "이미 가입된 이메일입니다"
- 잘못된 비밀번호 → 401 + "이메일 또는 비밀번호가 올바르지 않습니다"

---

### 2️⃣ 챗봇 중심 흐름 (Core Flow)

```mermaid
sequenceDiagram
    actor User
    participant FE as 프론트엔드
    participant BE as 백엔드
    participant DB as MySQL
    participant Bot as 챗봇 서버

    User->>FE: "병원비 도움이 필요해" 입력
    FE->>BE: POST /api/chat<br/>(JWT, message)
    BE->>BE: JWT에서 userId 추출
    BE->>DB: UserProfile 조회
    DB-->>BE: 프로필 정보
    BE->>Bot: POST /api/chat<br/>(message, userProfile)
    Bot->>Bot: LLM + RAG 분석
    Bot-->>BE: { reply, recommendedWelfareIds }
    BE->>DB: WelfareCommon + 자식 fetch (4개 출처 중 해당)
    DB-->>BE: 복지 상세 리스트 (출처 혼재 가능)
    BE-->>FE: { reply, welfares: [...] }
    FE->>User: 답변 + 추천 카드 표시
```

**예외 흐름:**
- 챗봇 서버 timeout (8초 초과) → 500 대신 사용자 친화적 메시지: "지금은 추천이 어려워요. 잠시 후 다시 시도해주세요."
- 챗봇이 반환한 복지 ID가 DB에 없음 → 해당 ID 누락하고 나머지만 반환 + 로깅
- 비로그인 사용자가 챗봇 사용 시도 → 401 + "로그인 후 이용 가능합니다"

**프로필 미설정 사용자 처리:**
- UserProfile이 없는 경우, 기본값(빈 프로필)을 챗봇에 전달하고 일반적인 추천 받음
- 또는 프론트에서 "프로필을 먼저 설정해주세요" 안내 (정책 결정 필요)

---

### 3️⃣ 카테고리 기반 탐색 (Alternative Flow)

```mermaid
sequenceDiagram
    actor User
    participant FE as 프론트엔드
    participant BE as 백엔드
    participant DB as MySQL

    User->>FE: 카테고리 "의료" 클릭
    FE->>BE: GET /api/welfares?category=의료&page=0&size=10<br/>(JWT 선택)
    alt 로그인 사용자
        BE->>DB: UserProfile 조회
        BE->>DB: WelfareCommon 조회<br/>(카테고리 + 프로필 조건)
    else 비로그인 사용자
        BE->>DB: WelfareCommon 조회 (카테고리만)
    end
    Note over DB: 4개 출처(중앙/지자체/민간/서울) 모두 통합 조회
    DB-->>BE: 페이지네이션된 복지 리스트
    BE-->>FE: 200 OK + 카드 리스트<br/>(welfareType으로 출처 구분 가능)
```

---

### 4️⃣ 마이페이지 / 프로필 설정 (Personalization Flow)

```mermaid
sequenceDiagram
    actor User
    participant FE as 프론트엔드
    participant BE as 백엔드
    participant DB as MySQL

    User->>FE: 마이페이지 진입
    FE->>BE: GET /api/users/me/profile (JWT)
    BE->>DB: UserProfile 조회 (없으면 빈 객체)
    BE-->>FE: 200 OK + 프로필

    User->>FE: 토글 UI로 정보 수정<br/>(독거, 장애, 다자녀 등)
    FE->>BE: PUT /api/users/me/profile (JWT, 변경된 필드)
    BE->>DB: UserProfile upsert
    BE-->>FE: 200 OK + 갱신된 프로필
```

---

### 5️⃣ 상세 확인 + 북마크 (Detail & Bookmark Flow)

```mermaid
sequenceDiagram
    actor User
    participant FE as 프론트엔드
    participant BE as 백엔드
    participant DB as MySQL

    User->>FE: 복지 카드 클릭
    FE->>BE: GET /api/welfares/{id}
    BE->>DB: WelfareCommon + 해당 자식 fetch join<br/>(welfareType에 따라 Central/Local/Private/Seoul 중 1개)
    DB-->>BE: 통합 데이터
    BE-->>FE: 200 OK + 상세 정보<br/>(자식별 다른 필드 포함)

    User->>FE: "저장하기" 클릭
    FE->>BE: POST /api/bookmarks/{welfareId} (JWT)
    BE->>DB: Bookmark 저장 (User ↔ WelfareCommon)
    BE-->>FE: 200 OK

    User->>FE: 마이페이지 → "내 북마크"
    FE->>BE: GET /api/bookmarks (JWT)
    BE->>DB: Bookmark + WelfareCommon 조인 조회
    BE-->>FE: 200 OK + 북마크 리스트
```

**예외 흐름:**
- 존재하지 않는 welfareId 북마크 시도 → 404 + "해당 복지 정보가 없습니다"
- 이미 북마크한 항목 다시 추가 시 → 200 (idempotent) 또는 409 (정책 결정)

---

## 🎯 시연 시나리오 (졸업 발표용)

발표 시 보여줄 가짜 사용자 시나리오 예시:

### 시나리오 A. "독거노인 김할머니"
- 프로필: 78세, 서울 강남구, 기초연금수급자, 독거, 만성질환
- 챗봇에 "병원비가 부담돼요" 입력
- 기대 추천: 노인 안검진(중앙부처), 의료비 지원(지자체), 긴급돌봄(중앙부처)

### 시나리오 B. "보훈 가족 이할아버지"
- 프로필: 72세, 경기 의정부, 보훈대상자, 부부 가구
- 챗봇에 "보훈 혜택 알려주세요" 입력
- 기대 추천: 보훈명예수당, 사망위로금 등 (지자체 — 의정부시 데이터 활용)

### 시나리오 C. "장애 노인 박할머니"
- 프로필: 67세, 서울 송파구, 장애 보유, 활동지원 필요
- 챗봇에 "활동지원 받을 수 있나요" 입력
- 기대 추천: 고령장애인 활동지원 사업 (서울복지포털 — `WelfareSeoul` 데이터 활용)

> 💡 시나리오 C는 **`WelfareSeoul` 자식 엔티티가 정상 동작함을 시연하는 핵심 시나리오** — 별도 자식으로 분리한 결정의 가치를 보여줌

---

## 📌 백엔드 구현 시 핵심 고려사항

1. **프로필 정보가 챗봇 추천의 핵심** — 프로필 없으면 일반 추천만 가능
2. **챗봇 서버는 외부 시스템** — 인터페이스로 분리, Mock 구현 필수
3. **노년층 친화 에러 메시지** — 5xx 에러도 사용자에게는 친화적 한글로
4. **응답 데이터 페이지네이션** — 한 번에 너무 많은 정보 X (인지 부하 고려)
5. **시연 가짜 사용자가 핵심** — 시드 데이터 다양성 확보 필수
6. **4개 출처 통합 조회** — 사용자에게는 단일 리스트로 보이지만, 내부적으로는 부모/자식 분리 구조

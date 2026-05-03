# MOZI Backend API Spec (Draft)

> Phase 0 작성 시점의 초안. 실제 구현이 끝난 Phase 6에서 `API_SPEC.md`로 자동 생성/정리한다.
> 본 문서는 프론트엔드 연계 전까지의 합의문 역할을 하며, 변경 시 PR/커밋으로 이력 남긴다.

---

## 1. 공통 응답 규격

### 1-1. 성공
```json
{
  "status": "SUCCESS",
  "message": "...",
  "data": { /* 엔드포인트별 payload */ }
}
```

### 1-2. 실패
```json
{
  "status": "ERROR",
  "message": "사용자 친화 한글 메시지",
  "errorCode": "WELFARE_NOT_FOUND",
  "timestamp": "2026-05-03T21:30:00"
}
```

### 1-3. 페이지네이션 (`data` 형태)
```json
{
  "items": [ /* T[] */ ],
  "page": 0,
  "size": 10,
  "totalCount": 47,
  "hasNext": true
}
```

### 1-4. 인증
- 헤더: `Authorization: Bearer <JWT>`
- 비로그인 정책 (Phase 0 결정):

| 기능 | 비회원 | 회원 |
|---|---|---|
| 회원가입 / 로그인 | ✅ | ✅ |
| 카테고리 기반 복지 조회 | ✅ (필터링 X) | ✅ (프로필 자동 필터링) |
| 복지 상세 조회 | ✅ | ✅ |
| 챗봇 사용 | ❌ (401) | ✅ |
| 프로필 설정 | ❌ (401) | ✅ |
| 북마크 | ❌ (401) | ✅ |

---

## 2. 엔드포인트 매트릭스

| # | 도메인 | Method | Path | 인증 | Request | Response (`data`) | Phase |
|---|---|---|---|---|---|---|---|
| 1 | Health | GET | `/api/health` | ❌ | - | `{ status: "UP" }` | Phase 1 |
| 2 | Auth | POST | `/api/auth/signup` | ❌ | `{ email, password }` | `{ userId }` | Phase 3 |
| 3 | Auth | POST | `/api/auth/login` | ❌ | `{ email, password }` | `{ accessToken, tokenType: "Bearer" }` | Phase 3 |
| 4 | UserProfile | GET | `/api/users/me/profile` | ✅ | - | `UserProfileDto` (없으면 빈 객체) | Phase 4 |
| 5 | UserProfile | PUT | `/api/users/me/profile` | ✅ | `UserProfileDto` (부분 필드 허용) | `UserProfileDto` (갱신본) | Phase 4 |
| 6 | Welfare | GET | `/api/welfares` | ⭕ Optional† | `category, region, welfareType, page=0, size=10` | 페이지(`WelfareSummaryDto[]`) | Phase 4 |
| 7 | Welfare | GET | `/api/welfares/{id}` | ⭕ Optional | - | `WelfareDetailDto` | Phase 4 |
| 8 | Bookmark | POST | `/api/bookmarks/{welfareId}` | ✅ | - | `{ bookmarkId }` (이미 있으면 200 idempotent) | Phase 4 |
| 9 | Bookmark | DELETE | `/api/bookmarks/{welfareId}` | ✅ | - | `{ deleted: true }` | Phase 4 |
| 10 | Bookmark | GET | `/api/bookmarks` | ✅ | `page=0, size=10` | 페이지(`WelfareSummaryDto[]`) | Phase 4 |
| 11 | Chat | POST | `/api/chat` | ✅ | `{ message, conversationId? }` | `{ reply, welfares: WelfareSummaryDto[], conversationId }` | Phase 5 |
| 12 | Category | GET | `/api/categories` | ❌ | `type=THEME\|STATUS` | `CategoryDto[]` | Phase 4 (선택) |

> † **Optional 인증**: 토큰이 있으면 사용자 `UserProfile`을 자동 필터 조건에 추가, 없으면 명시 query param 만으로 조회.

---

## 3. DTO 필드 요지

### 3-1. `UserProfileDto`
| 필드 | 타입 | 비고 |
|---|---|---|
| `birthDate` | `LocalDate` | nullable |
| `gender` | `enum { M, F, NONE }` | nullable |
| `sido` | `String` | 거주 시도 |
| `sigungu` | `String` | 거주 시군구 |
| `incomeType` | `String` | 기초연금수급자 등 |
| `householdType` | `String` | 독거 / 부부 / 조손 등 |
| `isLivingAlone` | `boolean` | 독거 여부 |
| `isDisabled` | `boolean` | |
| `isSingleParentGrandparent` | `boolean` | 한부모·조손 |
| `isMultiChild` | `boolean` | 다자녀 |
| `isMulticulturalNorthDefector` | `boolean` | 다문화·탈북민 |
| `isVeteran` | `boolean` | 보훈대상자 |

### 3-2. `WelfareSummaryDto` (목록·검색 카드용)
| 필드 | 타입 |
|---|---|
| `id` | `String` (자연키) |
| `title` | `String` |
| `summary` | `String` |
| `welfareType` | `enum { CENTRAL, LOCAL, PRIVATE, SEOUL }` |
| `organizationName` | `String` |
| `categories` | `CategoryDto[]` |

### 3-3. `WelfareDetailDto` (상세 조회 — 자식 종류별 필드 포함)
- 부모 공통 필드: `WelfareSummaryDto` 전체 + `targetAudience`, `applicationMethod`
- 자식별 nullable 필드 (4개 중 1개만 채워짐):
  - `centralDetail`: `{ supportYear, supportType, selectionCriteria, supportDetails, contactNumber, detailUrl, supportCycle, processSteps }`
  - `localDetail`: `{ regionName, supportYear, supportType, selectionCriteria, supportDetails, contact, detailUrl, supportCycle }`
  - `privateDetail`: `{ startDate, endDate, supportDetails, contactNumber, detailUrl, contactEmail, requiredDocuments }`
  - `seoulDetail`: `{ supportType, contactNumber, detailContent, supportCycle, requiredDocuments }`

### 3-4. `CategoryDto`
| 필드 | 타입 |
|---|---|
| `id` | `Long` |
| `code` | `String` |
| `name` | `String` |
| `type` | `enum { THEME, STATUS }` |

### 3-5. Chat 응답 (`POST /api/chat`)
```json
{
  "reply": "안녕하세요. 다음 복지 혜택을 추천드려요...",
  "welfares": [ /* WelfareSummaryDto[] */ ],
  "conversationId": "uuid"
}
```
- 챗봇 서버가 반환한 `recommendedWelfareIds`를 `WelfareCommon` 조회로 hydrate 후 반환.
- 누락된 ID는 응답에서 제외하고 서버 로그 남김.
- 챗봇 서버 timeout(8초) 시: `errorCode=CHATBOT_TIMEOUT`, message="지금은 추천이 어려워요. 잠시 후 다시 시도해주세요."

---

## 4. 주요 에러 코드 (Phase 6에서 `ERROR_CODES.md`로 분리)

| errorCode | HTTP | message (예시) |
|---|---|---|
| `EMAIL_ALREADY_EXISTS` | 409 | 이미 가입된 이메일입니다. |
| `INVALID_CREDENTIALS` | 401 | 이메일 또는 비밀번호가 올바르지 않습니다. |
| `UNAUTHORIZED` | 401 | 로그인 후 이용 가능합니다. |
| `WELFARE_NOT_FOUND` | 404 | 해당 복지 정보가 없습니다. |
| `BOOKMARK_NOT_FOUND` | 404 | 북마크가 존재하지 않습니다. |
| `CHATBOT_TIMEOUT` | 504 | 지금은 추천이 어려워요. 잠시 후 다시 시도해주세요. |
| `INTERNAL_ERROR` | 500 | 잠시 후 다시 시도해주세요. 문제가 계속되면 고객센터로 문의해주세요. |

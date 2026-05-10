package com.mozi.backend.domain.user.dto;

import com.mozi.backend.domain.user.entity.Gender;

import java.time.LocalDate;

/**
 * 프로필 부분 갱신(PUT) 요청 DTO. PATCH-like 동작을 위해 모든 필드가 nullable.
 *
 * 의미 단순화:
 *  - **null** (요청 본문에 키가 없거나 명시적 null): 해당 필드 변경하지 않음
 *  - **value**: 해당 값으로 갱신
 *
 * Jackson record + Optional<T> 조합은 absent와 explicit null을 모두 Optional.empty()로
 * 매핑해 구분이 불가능하므로, MVP 단계에서는 두 케이스를 모두 "무변경"으로 단순화한다.
 * "필드 클리어" 동작은 본 API에서 지원하지 않는다. 향후 명시적 클리어가 필요해지면
 * JsonNullable 라이브러리 도입을 검토.
 *
 * boolean 6종은 primitive로 받으면 null 표현 불가능하므로 Boolean(박싱)으로 받음.
 *
 * @param birthDate 생년월일
 * @param gender 성별 (M/F/NONE)
 * @param sido 거주 시도
 * @param sigungu 거주 시군구
 * @param incomeType 소득 유형
 * @param householdType 가구 형태
 * @param isLivingAlone 독거 여부
 * @param isDisabled 장애 여부
 * @param isSingleParentGrandparent 한부모·조손 여부
 * @param isMultiChild 다자녀 여부
 * @param isMulticulturalNorthDefector 다문화·탈북민 여부
 * @param isVeteran 보훈대상자 여부
 */
public record UserProfileUpdateRequest(
        LocalDate birthDate,
        Gender gender,
        String sido,
        String sigungu,
        String incomeType,
        String householdType,
        Boolean isLivingAlone,
        Boolean isDisabled,
        Boolean isSingleParentGrandparent,
        Boolean isMultiChild,
        Boolean isMulticulturalNorthDefector,
        Boolean isVeteran
) {
}
// 이 record의 역할: 부분 갱신 요청을 nullable 필드로 표현 (null=무변경, value=갱신).
// Jackson의 absent vs explicit null 구분 불가 한계로 두 케이스를 모두 "무변경"으로 통일.
// 모든 필드 누락도 허용 — 의미적으로는 "변경 없음" 호출이라 Validation 오류로 보지 않는다.

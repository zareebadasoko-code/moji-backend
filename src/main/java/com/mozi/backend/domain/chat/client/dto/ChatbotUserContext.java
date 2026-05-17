package com.mozi.backend.domain.chat.client.dto;

import com.mozi.backend.domain.user.entity.Gender;
import com.mozi.backend.domain.user.entity.HouseholdType;
import com.mozi.backend.domain.user.entity.IncomeType;
import com.mozi.backend.domain.user.entity.UserProfile;

import java.time.LocalDate;

/**
 * 챗봇 서버로 전송할 사용자 컨텍스트 record (외부 API 페이로드).
 *
 * UserProfile 엔티티를 외부로 그대로 노출하지 않기 위해 별도 DTO로 매핑한다.
 * 사용자가 프로필을 입력하지 않았으면 `profile = null`로 전송 — 챗봇 LLM이
 * 컨텍스트 없이도 일반적 답변을 줄 수 있도록 처리 권장 (CHATBOT_API_CONTRACT 참조).
 *
 * Step 3 재설계 임시 매핑:
 *  - 행정구역 코드(sidoCode/sigunguCode)는 그대로 전송 (Step 7에서 한글 라벨 변환 예정)
 *  - incomeType/householdType은 enum.label() 한글 라벨로 변환 전송
 *  - boolean 4종 (isDisabled/isMultiChild/isMulticulturalNorthDefector/isVeteran)
 *  - birthDate는 그대로 (Step 7에서 age 변환 추가 검토)
 *
 * `null`인 필드는 Jackson 기본 직렬화로 JSON에 그대로 포함됨 (챗봇 측에서 누락 처리).
 *
 * @param userId MOZI DB의 사용자 PK (Long)
 * @param profile UserProfile 8 필드 (null 가능 — 프로필 미입력 시)
 */
public record ChatbotUserContext(
        Long userId,
        Profile profile
) {

    /**
     * UserProfile 엔티티 → 외부 페이로드 변환.
     *
     * Lazy creation 정책상 UserProfile이 null일 수 있어 호출 측이 null 검사 후 본 메서드 호출 권장.
     * Step 7에서 본격 라벨 변환·age 변환을 마무리 예정 — 본 메서드는 그 중간 단계.
     *
     * @param userId 사용자 PK
     * @param userProfile 영속화된 UserProfile (null 아님)
     * @return profile 채워진 ChatbotUserContext
     */
    public static ChatbotUserContext from(Long userId, UserProfile userProfile) {
        return new ChatbotUserContext(
                userId,
                new Profile(
                        userProfile.getBirthDate(),
                        userProfile.getGender(),
                        userProfile.getSidoCode(),
                        userProfile.getSigunguCode(),
                        labelOf(userProfile.getIncomeType()),
                        labelOf(userProfile.getHouseholdType()),
                        userProfile.isDisabled(),
                        userProfile.isMultiChild(),
                        userProfile.isMulticulturalNorthDefector(),
                        userProfile.isVeteran()
                )
        );
    }

    /**
     * 프로필이 없는 사용자(가입 직후·미입력)를 위한 컨텍스트 — profile=null.
     *
     * @param userId 사용자 PK
     * @return userId만 채워진 ChatbotUserContext
     */
    public static ChatbotUserContext anonymous(Long userId) {
        return new ChatbotUserContext(userId, null);
    }

    /**
     * IncomeType enum → 한글 라벨 변환 (null-safe).
     *
     * 챗봇 서버가 한글 컨텍스트를 그대로 LLM에 전달하므로 코드/enum 이름이 아닌
     * 사용자 친화 라벨로 변환해 보낸다.
     *
     * @param incomeType IncomeType enum (null 가능)
     * @return 한글 라벨 또는 null
     */
    private static String labelOf(IncomeType incomeType) {
        return incomeType != null ? incomeType.label() : null;
    }

    /**
     * HouseholdType enum → 한글 라벨 변환 (null-safe).
     *
     * @param householdType HouseholdType enum (null 가능)
     * @return 한글 라벨 또는 null
     */
    private static String labelOf(HouseholdType householdType) {
        return householdType != null ? householdType.label() : null;
    }

    /**
     * 챗봇 서버로 전송할 프로필 페이로드.
     *
     * Step 3 재설계 후 8 필드 구조 — 행정구역은 코드, 소득·가구는 한글 라벨,
     * boolean은 4종. Step 7에서 행정구역도 한글 라벨로 변환하고 birthDate를 age로
     * 추가 변환할 예정.
     *
     * @param birthDate 생년월일
     * @param gender 성별 (M/F/NONE)
     * @param sidoCode 거주 시도 코드 (예: "11") — Step 7에서 라벨 변환 예정
     * @param sigunguCode 거주 시군구 코드 (예: "11680")
     * @param incomeType 소득 유형 한글 라벨 (예: "기초연금수급자")
     * @param householdType 가구 형태 한글 라벨 (예: "혼자 살아요 (독거)")
     * @param isDisabled 장애 여부
     * @param isMultiChild 다자녀 여부
     * @param isMulticulturalNorthDefector 다문화·탈북민 여부
     * @param isVeteran 보훈대상자 여부
     */
    public record Profile(
            LocalDate birthDate,
            Gender gender,
            String sidoCode,
            String sigunguCode,
            String incomeType,
            String householdType,
            boolean isDisabled,
            boolean isMultiChild,
            boolean isMulticulturalNorthDefector,
            boolean isVeteran
    ) {
    }
}
// 이 record의 역할: 챗봇 서버 외부 페이로드 정의 — UserProfile 노출 회피 + 외부 계약 안정성.
// Step 3 재설계 임시 매핑 — Step 7에서 라벨/age 변환 마무리 예정.

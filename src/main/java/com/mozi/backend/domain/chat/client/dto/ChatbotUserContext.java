package com.mozi.backend.domain.chat.client.dto;

import com.mozi.backend.domain.user.entity.Gender;
import com.mozi.backend.domain.user.entity.UserProfile;

import java.time.LocalDate;

/**
 * 챗봇 서버로 전송할 사용자 컨텍스트 record (외부 API 페이로드).
 *
 * UserProfile 엔티티를 외부로 그대로 노출하지 않기 위해 별도 DTO로 매핑한다.
 * 사용자가 프로필을 입력하지 않았으면 `profile = null`로 전송 — 챗봇 LLM이
 * 컨텍스트 없이도 일반적 답변을 줄 수 있도록 처리 권장 (CHATBOT_API_CONTRACT 참조).
 *
 * 12개 필드 전부 전송 — 챗봇 LLM이 어떤 필드를 활용할지 자율 판단.
 * `null`인 필드는 Jackson 기본 직렬화로 JSON에 그대로 포함됨 (챗봇 측에서 누락 처리).
 *
 * @param userId MOZI DB의 사용자 PK (Long)
 * @param profile UserProfile 12 필드 (null 가능 — 프로필 미입력 시)
 */
public record ChatbotUserContext(
        Long userId,
        Profile profile
) {

    /**
     * UserProfile 엔티티 → 외부 페이로드 변환.
     *
     * Lazy creation 정책상 UserProfile이 null일 수 있어 호출 측이 null 검사 후 본 메서드 호출 권장.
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
                        userProfile.getSido(),
                        userProfile.getSigungu(),
                        userProfile.getIncomeType(),
                        userProfile.getHouseholdType(),
                        userProfile.isLivingAlone(),
                        userProfile.isDisabled(),
                        userProfile.isSingleParentGrandparent(),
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
     * 챗봇 서버로 전송할 프로필 페이로드 (UserProfile의 12 필드 1:1 매핑).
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
    public record Profile(
            LocalDate birthDate,
            Gender gender,
            String sido,
            String sigungu,
            String incomeType,
            String householdType,
            boolean isLivingAlone,
            boolean isDisabled,
            boolean isSingleParentGrandparent,
            boolean isMultiChild,
            boolean isMulticulturalNorthDefector,
            boolean isVeteran
    ) {
    }
}
// 이 record의 역할: 챗봇 서버 외부 페이로드 정의 — UserProfile 노출 회피 + 외부 계약 안정성.
// 12 필드 전부 전송이 사용자 결정 — LLM이 자율적으로 활용/무시.

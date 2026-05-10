package com.mozi.backend.domain.welfare.dto;

import com.mozi.backend.domain.welfare.entity.WelfareType;

/**
 * GET /api/welfares 검색 조건 묶음 record.
 *
 * 컨트롤러가 @RequestParam들을 받아 본 record로 한 번에 묶은 뒤 서비스에 전달한다.
 * 메서드 시그니처가 7개 파라미터로 폭발하지 않게 하기 위함이며, 모든 파라미터는 선택사항이다.
 *
 * - keyword/category/region: null 또는 blank 허용. Specification 단계에서 무시 처리.
 * - welfareType: null이면 전체 출처 검색
 * - applyMyProfile: 기본 true, 비로그인이거나 프로필 미존재면 강제 false 처리는 서비스 책임
 * - page/size: 컨트롤러 기본값 (0, 10) 적용 후 서비스에서 size 클램프(1~50)
 *
 * @param keyword 키워드 (title + summary LIKE)
 * @param category 단일 카테고리 코드
 * @param region 지역명 (LOCAL 자식에만 적용)
 * @param welfareType 출처 필터
 * @param applyMyProfile 본인 프로필 조건 자동 적용 여부
 * @param page 0-based 페이지 번호
 * @param size 페이지 크기 (서비스에서 1~50 범위로 클램프)
 */
public record WelfareSearchCondition(
        String keyword,
        String category,
        String region,
        WelfareType welfareType,
        boolean applyMyProfile,
        int page,
        int size
) {
}
// 이 record의 역할: 검색 파라미터를 단일 객체로 묶어 컨트롤러 ↔ 서비스 시그니처를 단순화.

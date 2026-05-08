package com.mozi.backend.domain.category.repository;

import com.mozi.backend.domain.category.entity.WelfareCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * WelfareCategory N:M 매핑 영속성 접근 인터페이스.
 *
 * 현 phase 범위는 단일 복지의 카테고리 목록 조회만 노출. Phase 4 검색 API의
 * 동적 카테고리 필터링(?category=의료)은 Specification/QueryDSL로 별도 보강.
 */
public interface WelfareCategoryRepository extends JpaRepository<WelfareCategory, Long> {

    /**
     * 단일 복지에 매핑된 모든 카테고리 행 조회.
     *
     * Phase 4 상세 조회 API의 응답에서 categories[] 배열을 구성할 때 사용.
     * N+1을 피하려면 호출자가 Phase 4에서 fetch join 또는 EntityGraph 보강.
     *
     * @param welfareId 복지 자연키 (WLF/BOK/SEL prefix VARCHAR(12))
     * @return 해당 복지에 매핑된 WelfareCategory 행들 (없으면 빈 리스트)
     */
    List<WelfareCategory> findByWelfareCommon_Id(String welfareId);
}
// 이 인터페이스의 역할: 복지-카테고리 매핑의 영속성 진입점.
// 검색 API의 카테고리 필터링은 Phase 4에서 동적 쿼리(Specification 등)로 별도 구현.

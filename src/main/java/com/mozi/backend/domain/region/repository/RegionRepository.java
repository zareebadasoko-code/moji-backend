package com.mozi.backend.domain.region.repository;

import com.mozi.backend.domain.region.entity.Region;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Region 마스터 영속성 접근 인터페이스.
 *
 * 본 Step(1) 범위는 GET /api/regions 응답용 단순 조회 2종. UserProfile 저장 시
 * 코드 검증(existsBy…)은 Step 4에서 추가한다.
 */
public interface RegionRepository extends JpaRepository<Region, Long> {

    /**
     * 전체 region을 시도코드 → 시군구코드 오름차순으로 조회.
     *
     * 그루핑은 Service 레이어에서 수행. 정렬을 DB 쿼리에서 처리해 두면
     * Service의 LinkedHashMap 그루핑이 자연스럽게 시도 순서를 유지한다.
     *
     * @return 정렬된 전체 region 목록 (시드 적재 전이면 빈 리스트)
     */
    List<Region> findAllByOrderBySidoCodeAscSigunguCodeAsc();

    /**
     * 특정 시도의 시군구 목록을 시군구코드 오름차순으로 조회.
     *
     * @param sidoCode 시도 코드 (예: "11" = 서울특별시)
     * @return 해당 시도의 region 행들 (시드 적재 전이거나 미존재 시도면 빈 리스트)
     */
    List<Region> findBySidoCodeOrderBySigunguCodeAsc(String sidoCode);
}
// 이 인터페이스의 역할: Region 마스터의 단일 영속성 진입점.
// 시드 적재(Step 8) 후엔 read-only로 동작하므로 향후 캐시(@Cacheable) 도입도 고려 가능.

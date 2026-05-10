package com.mozi.backend.domain.welfare.service;

import com.mozi.backend.domain.bookmark.repository.BookmarkRepository;
import com.mozi.backend.domain.category.dto.CategoryDto;
import com.mozi.backend.domain.category.repository.WelfareCategoryRepository;
import com.mozi.backend.domain.user.entity.UserProfile;
import com.mozi.backend.domain.user.repository.UserProfileRepository;
import com.mozi.backend.domain.welfare.dto.WelfareDetailDto;
import com.mozi.backend.domain.welfare.dto.WelfareSearchCondition;
import com.mozi.backend.domain.welfare.dto.WelfareSummaryDto;
import com.mozi.backend.domain.welfare.entity.WelfareCommon;
import com.mozi.backend.domain.welfare.exception.WelfareNotFoundException;
import com.mozi.backend.domain.welfare.repository.WelfareCommonRepository;
import com.mozi.backend.domain.welfare.repository.spec.WelfareSpecifications;
import com.mozi.backend.global.common.PageResponse;
import com.mozi.backend.global.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 복지 검색·상세 조회 비즈니스 로직.
 *
 * 핵심 정책:
 * - Optional auth: principal이 null이면 비로그인 흐름 (applyMyProfile 무시 + isBookmarked=false)
 * - applyMyProfile=true(default) + 로그인 + 프로필 row 존재 시에만 본인 STATUS 코드 자동 매핑
 * - N+1 회피: 검색 결과의 categories와 isBookmarked를 각각 한 번의 IN 쿼리로 배치 lookup
 * - 정렬: createdAt DESC 고정 (최신순)
 * - size 클램프: 1~50 범위로 강제
 * - 상세 응답의 4 children 분기는 WelfareDetailDto.of() 안에서 instanceof 패턴 매칭
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WelfareService {

    /** size 파라미터의 허용 최대치. 노년층 사용성 + N+1 회피 batch 한도 고려. */
    private static final int MAX_PAGE_SIZE = 50;

    private final WelfareCommonRepository welfareRepository;
    private final WelfareCategoryRepository welfareCategoryRepository;
    private final BookmarkRepository bookmarkRepository;
    private final UserProfileRepository userProfileRepository;

    /**
     * 동적 검색 + 페이지네이션.
     *
     * 흐름:
     * 1) principal/applyMyProfile 정규화 → 적용 가능한 STATUS 코드 추출
     * 2) Specification 조립 (keyword + welfareType + region + categoryCodes)
     * 3) Page 조회 (createdAt DESC, size 클램프)
     * 4) categories/isBookmarked batch IN lookup (N+1 회피)
     * 5) WelfareSummaryDto로 변환해 PageResponse 래핑
     *
     * @param condition 검색 조건 묶음
     * @param principal SecurityContext의 인증 사용자 (비로그인 시 null)
     * @return 페이지 응답
     */
    public PageResponse<WelfareSummaryDto> search(WelfareSearchCondition condition, AuthenticatedUser principal) {
        Long userId = principal != null ? principal.userId() : null;
        // applyMyProfile 적용 조건: 로그인 + 프로필 row 존재 + 명시적 false 아님
        boolean apply = condition.applyMyProfile() && userId != null;
        UserProfile profile = apply ? userProfileRepository.findByUser_Id(userId).orElse(null) : null;
        List<String> profileStatusCodes = profile != null ? extractStatusCodesFromProfile(profile) : List.of();

        // category(단일) + 프로필 STATUS 코드들을 합쳐 한 번의 IN 쿼리로 처리
        List<String> categoryCodes = new ArrayList<>(profileStatusCodes);
        if (condition.category() != null && !condition.category().isBlank()) {
            categoryCodes.add(condition.category().trim());
        }

        // 모든 spec은 입력값이 비어 있으면 conjunction()을 반환하므로 null 우려 없이 직접 체이닝 가능
        Specification<WelfareCommon> spec = WelfareSpecifications.byKeyword(condition.keyword())
                .and(WelfareSpecifications.byWelfareType(condition.welfareType()))
                .and(WelfareSpecifications.byRegion(condition.region()))
                .and(WelfareSpecifications.byCategoryCodes(categoryCodes));

        // size 클램프: 1~50 범위 강제
        int clampedSize = Math.min(Math.max(condition.size(), 1), MAX_PAGE_SIZE);
        int safePage = Math.max(condition.page(), 0);
        Pageable pageable = PageRequest.of(safePage, clampedSize, Sort.by("createdAt").descending());
        Page<WelfareCommon> page = welfareRepository.findAll(spec, pageable);

        // N+1 회피: 페이지의 welfare ID들로 categories와 isBookmarked를 각 한 번의 IN으로 조회
        List<String> ids = page.getContent().stream().map(WelfareCommon::getId).toList();
        Map<String, List<CategoryDto>> categoryMap = loadCategoryMap(ids);
        Set<String> bookmarkedIds = userId != null ? loadBookmarkedIds(userId, ids) : Set.of();

        return PageResponse.from(page, w -> WelfareSummaryDto.of(
                w,
                categoryMap.getOrDefault(w.getId(), List.of()),
                bookmarkedIds.contains(w.getId())
        ));
    }

    /**
     * 단일 복지 상세 조회.
     *
     * JOINED 매핑 덕에 findById는 자식 인스턴스(WelfareCentral/Local/Private/Seoul)를 반환하며,
     * WelfareDetailDto.of()의 instanceof 분기가 자식 detail 1개만 채운다.
     *
     * @param welfareId 자연키 (VARCHAR 12)
     * @param principal 인증 사용자 (비로그인 null)
     * @return 부모 + 자식 detail 1개 + categories + isBookmarked
     * @throws WelfareNotFoundException 해당 ID row 부재
     */
    public WelfareDetailDto getDetail(String welfareId, AuthenticatedUser principal) {
        WelfareCommon welfare = welfareRepository.findById(welfareId)
                .orElseThrow(WelfareNotFoundException::new);
        List<CategoryDto> categories = welfareCategoryRepository.findByWelfareCommon_Id(welfareId).stream()
                .map(wc -> CategoryDto.from(wc.getCategory()))
                .toList();
        // 단일 조회는 IN 배치보다 existsBy 한 번 호출이 더 단순하고 비용도 작음
        boolean isBookmarked = principal != null
                && bookmarkRepository.existsByUser_IdAndWelfareCommon_Id(principal.userId(), welfareId);
        return WelfareDetailDto.of(welfare, categories, isBookmarked);
    }

    /**
     * 검색 결과의 welfare ID 목록에 대한 카테고리 매핑을 한 번에 조회한 뒤 ID별로 그루핑.
     *
     * EntityGraph 덕에 category까지 함께 fetch되어 LAZY 추가 쿼리 없음.
     *
     * @param welfareIds 페이지의 welfare ID 목록 (최대 size)
     * @return welfareId → CategoryDto[] 매핑 (없으면 빈 리스트)
     */
    private Map<String, List<CategoryDto>> loadCategoryMap(Collection<String> welfareIds) {
        if (welfareIds.isEmpty()) {
            return Map.of();
        }
        return welfareCategoryRepository.findByWelfareCommon_IdIn(welfareIds).stream()
                .collect(Collectors.groupingBy(
                        wc -> wc.getWelfareCommon().getId(),
                        Collectors.mapping(wc -> CategoryDto.from(wc.getCategory()), Collectors.toList())
                ));
    }

    /**
     * 사용자의 북마크 row 중 페이지의 welfare ID들에 해당하는 것만 한 번에 조회 → Set으로 변환.
     *
     * @param userId 인증 사용자 PK
     * @param welfareIds 페이지의 welfare ID 목록
     * @return 사용자가 북마크한 welfare ID Set
     */
    private Set<String> loadBookmarkedIds(Long userId, Collection<String> welfareIds) {
        if (welfareIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(bookmarkRepository.findWelfareIdsByUser_IdAndWelfareCommon_IdIn(userId, welfareIds));
    }

    /**
     * UserProfile의 boolean 5종을 STATUS 카테고리 코드로 매핑.
     *
     * - isVeteran → STS001 (보훈대상자)
     * - isDisabled → STS003 (장애인)
     * - isSingleParentGrandparent → STS004 (한부모·조손)
     * - isMultiChild → STS005 (다자녀)
     * - isMulticulturalNorthDefector → STS006 (다문화·탈북민)
     *
     * STS002(저소득)와 STS007(퇴직자)은 명시 매핑 X — UserProfile에 직접 매핑되는
     * boolean 필드가 없어 incomeType 기반 추론이 필요하나 부정확한 결과 위험으로 미적용.
     * 사용자가 query param `category=STS002` 명시 호출 시에만 적용된다.
     *
     * @param profile 영속화된 UserProfile (null 아님)
     * @return 해당 사용자에게 적용 가능한 STATUS 코드들 (어느 boolean도 true 아니면 빈 리스트)
     */
    private List<String> extractStatusCodesFromProfile(UserProfile profile) {
        List<String> codes = new ArrayList<>();
        if (profile.isVeteran()) codes.add("STS001");
        if (profile.isDisabled()) codes.add("STS003");
        if (profile.isSingleParentGrandparent()) codes.add("STS004");
        if (profile.isMultiChild()) codes.add("STS005");
        if (profile.isMulticulturalNorthDefector()) codes.add("STS006");
        return codes;
    }
}
// 이 클래스의 역할: 검색·상세 조회 흐름의 단일 진입점. Specification 조립과 N+1 회피 batch lookup을 담당.
// applyMyProfile 분기 + STATUS 매핑이 이 서비스의 가장 핵심 비즈니스 로직.
// 단일 상세 조회는 N+1 우려가 없어 단순 existsBy로 isBookmarked를 채운다.

package com.mozi.backend.domain.user.service;

import com.mozi.backend.domain.user.dto.UserProfileResponse;
import com.mozi.backend.domain.user.dto.UserProfileUpdateRequest;
import com.mozi.backend.domain.user.entity.User;
import com.mozi.backend.domain.user.entity.UserProfile;
import com.mozi.backend.domain.user.exception.UserNotFoundException;
import com.mozi.backend.domain.user.repository.UserProfileRepository;
import com.mozi.backend.domain.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UserProfile 조회/갱신 비즈니스 로직.
 *
 * 핵심 정책:
 * (1) Lazy creation — 회원가입 시점에 프로필 row 미생성. 첫 PUT에서 emptyFor로 생성.
 * (2) GET은 row 부재 시 isCompleted=false인 빈 응답을 반환 (예외 X).
 * (3) PUT은 absent/explicit-null/value 3-state semantics를 엔티티 applyUpdate가 처리.
 *
 * 클래스 레벨에 @Transactional(readOnly=true)를 두고 갱신 메서드만 @Transactional로 덮어써
 * 조회 트랜잭션을 가볍게 유지한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserProfileService {

    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;

    /**
     * 인증된 사용자의 프로필을 조회한다.
     *
     * Lazy creation 정책상 row가 없을 수 있으며, 그 경우 isCompleted=false인
     * 빈 응답을 반환한다. 클라이언트는 이 플래그로 강제 입력 화면 진입을 결정.
     *
     * @param userId SecurityContext에서 추출한 인증 사용자 PK
     * @return 프로필 응답 DTO (row 부재 시 isCompleted=false인 empty)
     */
    public UserProfileResponse getMyProfile(Long userId) {
        return userProfileRepository.findByUser_Id(userId)
                .map(UserProfileResponse::from)
                .orElseGet(UserProfileResponse::empty);
    }

    /**
     * 인증된 사용자의 프로필을 부분 갱신한다 (PATCH-like, lazy creation 포함).
     *
     * 흐름:
     * 1) row 부재 시 emptyFor로 신규 생성 후 save (lazy creation 완성)
     * 2) applyUpdate로 absent/null/value 3-state 처리 — dirty checking이 UPDATE 발행
     * 3) 갱신본을 응답 DTO로 변환해 반환
     *
     * @param userId 인증 사용자 PK
     * @param request 부분 갱신 요청 (Optional 박싱 필드)
     * @return 갱신본 응답 DTO (isCompleted=true)
     * @throws UserNotFoundException SecurityContext에 userId가 있지만 DB에 user가 없는 모순 케이스
     */
    @Transactional
    public UserProfileResponse updateMyProfile(Long userId, UserProfileUpdateRequest request) {
        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
        // Lazy creation: row 없으면 emptyFor로 생성 후 save
        UserProfile profile = userProfileRepository.findByUser_Id(userId)
                .orElseGet(() -> userProfileRepository.save(UserProfile.emptyFor(user)));
        profile.applyUpdate(request);
        return UserProfileResponse.from(profile);
    }
}
// 이 클래스의 역할: UserProfile lifecycle(GET/PUT)의 단일 진입점.
// Lazy creation + 3-state partial update가 핵심 — 두 정책의 조합이 "프로필이 없을 수도 있고
// 일부만 채워질 수도 있다"는 Phase 4-1의 사용자 흐름 요구사항을 그대로 표현한다.

package com.mozi.backend.domain.user.entity;

import com.mozi.backend.global.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 추천 알고리즘에 사용되는 사용자 맞춤 정보 엔티티.
 *
 * User와 1:1로 연결되며, 회원가입 시점이 아니라 사용자가 처음으로
 * 프로필을 입력하는 시점(첫 PUT /api/users/me/profile 호출)에 lazy로 생성.
 * 따라서 row 존재 여부 자체가 API_SPEC §4-1의 isCompleted 플래그 의미를 갖는다.
 *
 * boolean 6종은 모두 NOT NULL + default false (primitive boolean)로 두고,
 * 부분 갱신 시 null=무변경 / true·false=명시적 변경의 구분은 DTO 레이어에서 처리.
 */
@Entity
@Getter
@Table(
        name = "user_profile",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_profile_user_id", columnNames = "user_id")
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfile extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    @Column(length = 20)
    private String sido;

    @Column(length = 40)
    private String sigungu;

    @Column(name = "income_type", length = 30)
    private String incomeType;

    @Column(name = "household_type", length = 30)
    private String householdType;

    @Column(name = "is_living_alone", nullable = false)
    private boolean isLivingAlone;

    @Column(name = "is_disabled", nullable = false)
    private boolean isDisabled;

    @Column(name = "is_single_parent_grandparent", nullable = false)
    private boolean isSingleParentGrandparent;

    @Column(name = "is_multi_child", nullable = false)
    private boolean isMultiChild;

    @Column(name = "is_multicultural_north_defector", nullable = false)
    private boolean isMulticulturalNorthDefector;

    @Column(name = "is_veteran", nullable = false)
    private boolean isVeteran;

    private UserProfile(User user) {
        this.user = user;
    }

    /**
     * User에 연결된 빈 프로필을 생성하는 정적 팩토리.
     *
     * 첫 PUT 호출 시 서비스 레이어가 호출. 모든 nullable 필드는 null,
     * boolean 필드는 primitive 기본값인 false로 초기화된 상태.
     *
     * @param user 이 프로필이 속할 사용자 (이미 영속화된 상태여야 cascade 동작)
     * @return user_id만 채워진 빈 프로필 엔티티
     */
    public static UserProfile emptyFor(User user) {
        return new UserProfile(user);
    }
}
// 이 클래스의 역할: 추천에 쓰일 사용자 맞춤 조건 보관.
// Lazy creation 정책: 회원가입 직후엔 row 없음 → GET 시 빈 객체 응답 + isCompleted=false.
// 첫 PUT 호출 시 emptyFor()로 row 생성 후 부분 갱신.
// User 삭제 시 cascade로 함께 삭제됨 (User.@OneToOne(cascade=ALL, orphanRemoval=true)).

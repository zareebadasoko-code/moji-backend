package com.mozi.backend.domain.user.service;

import com.mozi.backend.domain.user.dto.UserProfileResponse;
import com.mozi.backend.domain.user.dto.UserProfileUpdateRequest;
import com.mozi.backend.domain.user.entity.Gender;
import com.mozi.backend.domain.user.entity.User;
import com.mozi.backend.domain.user.entity.UserProfile;
import com.mozi.backend.domain.user.exception.UserNotFoundException;
import com.mozi.backend.domain.user.repository.UserProfileRepository;
import com.mozi.backend.domain.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UserProfileService 단위 테스트.
 *
 * 검증 대상:
 *  - getMyProfile: row 존재/부재 시 isCompleted 분기
 *  - updateMyProfile: lazy creation, partial update (null=무변경), 모든 null 호출
 *  - userId가 DB에 없는 모순 케이스(UserNotFoundException)
 */
@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private UserProfileRepository userProfileRepository;

    @InjectMocks
    private UserProfileService userProfileService;

    /**
     * row 없음 → isCompleted=false인 빈 응답.
     */
    @Test
    void getMyProfile_프로필없음_isCompletedFalse() {
        when(userProfileRepository.findByUser_Id(1L)).thenReturn(Optional.empty());

        UserProfileResponse res = userProfileService.getMyProfile(1L);

        assertThat(res.isCompleted()).isFalse();
        assertThat(res.birthDate()).isNull();
        assertThat(res.isVeteran()).isNull();
    }

    /**
     * row 존재 → isCompleted=true + 모든 필드 매핑.
     */
    @Test
    void getMyProfile_프로필있음_isCompletedTrue() {
        User user = User.of("ok@mozi.test", "$2a$10$h");
        ReflectionTestUtils.setField(user, "id", 1L);
        UserProfile profile = UserProfile.fullFor(user,
                LocalDate.of(1948, 3, 1), Gender.F,
                "서울특별시", "강남구",
                "기초연금수급자", "독거",
                true, false, false, false, false, false);
        when(userProfileRepository.findByUser_Id(1L)).thenReturn(Optional.of(profile));

        UserProfileResponse res = userProfileService.getMyProfile(1L);

        assertThat(res.isCompleted()).isTrue();
        assertThat(res.gender()).isEqualTo(Gender.F);
        assertThat(res.sido()).isEqualTo("서울특별시");
        assertThat(res.isLivingAlone()).isTrue();
        assertThat(res.isVeteran()).isFalse();
    }

    /**
     * Lazy creation: row 부재 시 emptyFor로 생성 후 save 호출.
     */
    @Test
    void updateMyProfile_프로필없음_lazyCreation호출() {
        User user = User.of("ok@mozi.test", "$2a$10$h");
        ReflectionTestUtils.setField(user, "id", 1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userProfileRepository.findByUser_Id(1L)).thenReturn(Optional.empty());
        when(userProfileRepository.save(any(UserProfile.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        UserProfileUpdateRequest req = new UserProfileUpdateRequest(
                LocalDate.of(1955, 1, 1),
                null, null, null, null, null,
                null, null, null, null, null, null);

        UserProfileResponse res = userProfileService.updateMyProfile(1L, req);

        verify(userProfileRepository).save(any(UserProfile.class));   // lazy creation
        assertThat(res.isCompleted()).isTrue();
        assertThat(res.birthDate()).isEqualTo(LocalDate.of(1955, 1, 1));
    }

    /**
     * 일부 필드만 지정 → 지정된 필드만 변경, 나머지 원본 유지.
     */
    @Test
    void updateMyProfile_부분필드만지정_지정된필드만변경() {
        User user = User.of("ok@mozi.test", "$2a$10$h");
        ReflectionTestUtils.setField(user, "id", 1L);
        UserProfile existing = UserProfile.fullFor(user,
                LocalDate.of(1948, 3, 1), Gender.F,
                "서울특별시", "강남구",
                "기초연금수급자", "독거",
                true, false, false, false, false, false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userProfileRepository.findByUser_Id(1L)).thenReturn(Optional.of(existing));

        // sigungu만 변경
        UserProfileUpdateRequest req = new UserProfileUpdateRequest(
                null, null, null, "송파구", null, null,
                null, null, null, null, null, null);

        UserProfileResponse res = userProfileService.updateMyProfile(1L, req);

        assertThat(res.sido()).isEqualTo("서울특별시");        // 무변경
        assertThat(res.sigungu()).isEqualTo("송파구");          // 변경됨
        assertThat(res.gender()).isEqualTo(Gender.F);            // 무변경
        assertThat(res.isLivingAlone()).isTrue();                // 무변경
        verify(userProfileRepository, never()).save(any(UserProfile.class));   // 기존 row, save 호출 X (dirty checking)
    }

    /**
     * 모든 필드 null → 무변경. (옵션 C: null=무변경 의미)
     */
    @Test
    void updateMyProfile_모든필드null_무변경() {
        User user = User.of("ok@mozi.test", "$2a$10$h");
        ReflectionTestUtils.setField(user, "id", 1L);
        UserProfile existing = UserProfile.fullFor(user,
                LocalDate.of(1948, 3, 1), Gender.F,
                "서울특별시", "강남구",
                "기초연금수급자", "독거",
                true, false, false, false, false, false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userProfileRepository.findByUser_Id(1L)).thenReturn(Optional.of(existing));

        UserProfileUpdateRequest req = new UserProfileUpdateRequest(
                null, null, null, null, null, null,
                null, null, null, null, null, null);

        UserProfileResponse res = userProfileService.updateMyProfile(1L, req);

        assertThat(res.gender()).isEqualTo(Gender.F);
        assertThat(res.sido()).isEqualTo("서울특별시");
        assertThat(res.sigungu()).isEqualTo("강남구");
        assertThat(res.isLivingAlone()).isTrue();
    }

    /**
     * boolean 명시적 갱신: null → 무변경, false → 명시 false, true → 명시 true.
     */
    @Test
    void updateMyProfile_boolean필드_명시적갱신() {
        User user = User.of("ok@mozi.test", "$2a$10$h");
        ReflectionTestUtils.setField(user, "id", 1L);
        UserProfile existing = UserProfile.fullFor(user,
                null, null, null, null, null, null,
                true, false, false, false, false, false);   // isLivingAlone=true 시작
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userProfileRepository.findByUser_Id(1L)).thenReturn(Optional.of(existing));

        // isLivingAlone을 명시적 false로 갱신, isVeteran true로 갱신, 나머지 null
        UserProfileUpdateRequest req = new UserProfileUpdateRequest(
                null, null, null, null, null, null,
                false, null, null, null, null, true);

        UserProfileResponse res = userProfileService.updateMyProfile(1L, req);

        assertThat(res.isLivingAlone()).isFalse();   // true → false 갱신됨
        assertThat(res.isVeteran()).isTrue();         // false → true 갱신됨
        assertThat(res.isDisabled()).isFalse();       // null → 무변경 (원본 false 유지)
    }

    /**
     * userId가 DB에 없는 모순 케이스 → UserNotFoundException.
     */
    @Test
    void updateMyProfile_user없음_UserNotFoundException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        UserProfileUpdateRequest req = new UserProfileUpdateRequest(
                LocalDate.of(1955, 1, 1),
                null, null, null, null, null, null, null, null, null, null, null);

        assertThatThrownBy(() -> userProfileService.updateMyProfile(99L, req))
                .isInstanceOf(UserNotFoundException.class);
    }
}
// 이 테스트의 역할: UserProfileService의 모든 분기를 결정적으로 검증.
// 옵션 C 기준: null=무변경, value=갱신 의미만 검증한다 (클리어 의미 폐기).

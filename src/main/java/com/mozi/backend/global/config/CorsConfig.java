package com.mozi.backend.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * 프론트엔드(다른 Origin)에서 본 백엔드 API를 호출할 수 있도록 CORS 정책을 정의한다.
 *
 * 본 빈은 SecurityConfig의 .cors() 단계에서 자동 적용된다 — Spring Security가
 * CorsConfigurationSource 타입 빈을 컨텍스트에서 찾아 사용한다.
 *
 * 허용 정책:
 *  - Origin: 프로파일별 yml 의 cors.allowed-origins (콤마 구분) 에서 주입
 *      · local: http://localhost:5173, http://localhost:3000 (application-local.yml)
 *      · prod : EC2 환경변수 CORS_ALLOWED_ORIGINS 가 application-prod.yml 을 통해 주입
 *  - Method: GET / POST / PUT / DELETE / OPTIONS (PATCH는 현재 미사용)
 *  - Header: Authorization (JWT) / Content-Type (JSON)
 *  - Credentials: false (현 인증은 헤더 토큰 방식이라 쿠키 자격증명 불필요)
 *
 * 운영에서 Origin 추가/변경은 EC2 환경변수만 바꾸고 systemctl restart 로 적용 가능 (재빌드 불필요).
 */
@Configuration
public class CorsConfig {

    /**
     * 허용할 Origin 목록 (콤마 구분 문자열).
     *
     * yml 의 cors.allowed-origins 또는 EC2 환경변수 CORS_ALLOWED_ORIGINS 에서 주입.
     * 와일드카드(*) 금지 — 보안 + allowCredentials 조합 호환성.
     */
    @Value("${cors.allowed-origins}")
    private String allowedOriginsCsv;

    /**
     * Spring Security와 통합되는 CORS 설정 빈.
     *
     * `/api/**` 경로에만 정책을 적용한다 — 도메인 외 경로(루트 등)는 영향 X.
     *
     * @return URL 기반 CORS 설정 소스
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // 콤마 구분 문자열 → List<String>. 공백 trim 으로 "a, b" 같은 입력도 안전 처리
        List<String> origins = Arrays.stream(allowedOriginsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of(
                HttpMethod.GET.name(),
                HttpMethod.POST.name(),
                HttpMethod.PUT.name(),
                HttpMethod.DELETE.name(),
                HttpMethod.OPTIONS.name()
        ));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(false);
        // preflight 응답 캐시 — 동일 요청 반복 시 OPTIONS 호출 줄여 응답성 향상
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
// 이 클래스의 역할: 프로파일별 yml(cors.allowed-origins) 또는 EC2 환경변수(CORS_ALLOWED_ORIGINS)에서
// 허용 Origin 목록을 주입받아 /api/** 경로에 CORS 정책을 단일 지점에서 정의한다.

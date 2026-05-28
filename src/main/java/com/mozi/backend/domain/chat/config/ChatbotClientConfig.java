package com.mozi.backend.domain.chat.config;

import com.mozi.backend.global.config.ChatbotProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 챗봇 서버 실 호출용 RestClient 빈 등록 — `mozi.chatbot.mock-enabled=false`일 때만 활성.
 *
 * Phase 2 (2026-05-25) 부터 실 구현체 {@link com.mozi.backend.domain.chat.client.RestChatbotClient}
 * 가 같은 ConditionalOnProperty 로 자동 등록되어 본 RestClient 빈을 주입받는다.
 *
 * SLA·헤더 형식·타임아웃 변경 시 본 빈만 갱신하면 됨 — 호출 측은 RestClient API 만 의존.
 */
@Configuration
@ConditionalOnProperty(name = "mozi.chatbot.mock-enabled", havingValue = "false", matchIfMissing = false)
@RequiredArgsConstructor
public class ChatbotClientConfig {

    private final ChatbotProperties properties;

    /**
     * 챗봇 서버 호출 전용 RestClient 빈.
     *
     * `RestClient.builder()`로 baseUrl + 기본 헤더 + 타임아웃 설정. 단,
     * `SimpleClientHttpRequestFactory`는 connect/read timeout 모두 동일하게 적용.
     * 챗봇 서버 SLA에 따라 timeout 분리가 필요해지면 `JdkClientHttpRequestFactory`로 변경 검토.
     *
     * @return 챗봇 서버 호출용 RestClient (X-API-Key 헤더 + 타임아웃 적용)
     */
    @Bean
    public RestClient chatbotRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(properties.timeoutSeconds());
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);

        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .defaultHeader("X-API-Key", properties.apiKey())
                .requestFactory(requestFactory)
                .build();
    }

}
// 이 클래스의 역할: 실 챗봇 서버 호출용 RestClient 빈 등록 (mock-enabled=false 활성).
// RestChatbotClient(@Component) 가 본 빈을 주입받아 호출. Mock 과 배타적 활성.

package com.mozi.backend.domain.chat.client;

import com.mozi.backend.domain.chat.client.dto.ChatbotRequest;
import com.mozi.backend.domain.chat.client.dto.ChatbotResponse;
import com.mozi.backend.domain.chat.exception.ChatbotInvalidResponseException;
import com.mozi.backend.domain.chat.exception.ChatbotTimeoutException;
import com.mozi.backend.domain.chat.exception.ChatbotUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;

/**
 * 챗봇 서버 호출 실 구현체 — `mozi.chatbot.mock-enabled=false` 일 때만 활성.
 *
 * 호출 경로:
 *  - baseUrl: ChatbotProperties.baseUrl (예: https://chatbot.trycloudflare.com)
 *  - path: /chat (docs/CHATBOT_API_CONTRACT.md §2)
 *  - 헤더: X-API-Key (ChatbotClientConfig.chatbotRestClient 에서 기본 헤더로 사전 주입)
 *
 * 예외 매핑 정책 (도메인 예외로 변환되어 GlobalExceptionHandler 가 통일된 ApiResponse 로 응답):
 *  - I/O 타임아웃 (SocketTimeoutException) → {@link ChatbotTimeoutException} → 504
 *  - 그 외 I/O 실패 (DNS 실패, connection refused 등) → {@link ChatbotUnavailableException} → 503
 *  - 5xx 응답 → {@link ChatbotUnavailableException} → 503
 *  - 4xx 응답 → {@link ChatbotInvalidResponseException} → 502 (계약 위반 신호)
 *  - JSON 역직렬화 실패 또는 필수 필드 누락 → {@link ChatbotInvalidResponseException} → 502
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "mozi.chatbot.mock-enabled", havingValue = "false")
public class RestChatbotClient implements ChatbotClient {

    /** 챗봇 서버 엔드포인트 path. baseUrl 뒤에 RestClient 가 자동 결합. */
    private static final String CHAT_PATH = "/chat";

    private final RestClient chatbotRestClient;

    public RestChatbotClient(RestClient chatbotRestClient) {
        this.chatbotRestClient = chatbotRestClient;
    }

    /**
     * 챗봇 서버에 POST /chat 호출 후 응답을 도메인 객체로 반환.
     *
     * 본 메서드는 {@link ChatService} 트랜잭션 외부에서 호출되어야 한다 — LLM 추론 시간이
     * 길어 DB lock 을 잡고 있으면 안 됨. (이미 ChatService 에서 분리 되어 있음.)
     *
     * @param request message + conversationId + user 컨텍스트
     * @return 챗봇이 반환한 reply + conversationId + recommendedWelfareIds
     * @throws ChatbotTimeoutException 응답 시간 초과
     * @throws ChatbotUnavailableException 챗봇 서버 5xx 또는 연결 실패
     * @throws ChatbotInvalidResponseException 4xx 또는 응답 스키마 위반
     */
    @Override
    public ChatbotResponse send(ChatbotRequest request) {
        try {
            ChatbotResponse response = chatbotRestClient.post()
                    .uri(CHAT_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatbotResponse.class);

            // 필수 필드 누락 = 스키마 위반 (계약서 §2 응답 표 기준)
            // recommendedWelfareIds 는 빈 배열 허용 (§2.6) 이지만 null 은 위반
            if (response == null
                    || response.reply() == null
                    || response.recommendedWelfareIds() == null) {
                log.warn("Chatbot response missing required fields: response={}", response);
                throw new ChatbotInvalidResponseException();
            }
            return response;
        } catch (ResourceAccessException e) {
            // 네트워크 단절·DNS 실패·타임아웃 모두 ResourceAccessException 으로 래핑됨
            if (e.getCause() instanceof SocketTimeoutException) {
                log.warn("Chatbot call timed out: {}", e.getMessage());
                throw new ChatbotTimeoutException();
            }
            log.warn("Chatbot connection failed: {}", e.getMessage());
            throw new ChatbotUnavailableException();
        } catch (RestClientResponseException e) {
            // HTTP 응답이 4xx/5xx 인 경우 — 응답 본문 로그로 챗봇팀 디버깅 신호 남김
            if (e.getStatusCode().is5xxServerError()) {
                log.warn("Chatbot 5xx response: status={}, body={}",
                        e.getStatusCode().value(), e.getResponseBodyAsString());
                throw new ChatbotUnavailableException();
            }
            log.warn("Chatbot 4xx response (request schema mismatch?): status={}, body={}",
                    e.getStatusCode().value(), e.getResponseBodyAsString());
            throw new ChatbotInvalidResponseException();
        } catch (RestClientException e) {
            // JSON 역직렬화 실패 등 그 외 RestClient 계열 예외 — 계약 위반으로 분류
            log.warn("Chatbot response parse error: {}", e.getMessage());
            throw new ChatbotInvalidResponseException();
        }
    }
}
// 이 클래스의 역할: 챗봇 서버 실 호출 + 외부 예외를 도메인 예외 3종으로 변환.
// RestClient 빈은 ChatbotClientConfig 가 baseUrl + X-API-Key + 타임아웃으로 사전 구성.
// Mock 비활성 (mozi.chatbot.mock-enabled=false) 시 자동 등록되어 MockChatbotClient 와 배타적 활성.

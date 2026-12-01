package com.mozi.backend.global.exception;

import com.mozi.backend.domain.user.entity.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GlobalExceptionHandler가 요청 본문을 읽지 못한 경우를 400으로 바꾸는지 확인하는 테스트.
 *
 * DB와 보안 설정 없이 예외 처리만 검증하려고, 테스트 전용 컨트롤러 하나에
 * 전역 핸들러만 붙인 standalone MockMvc를 사용한다.
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new BodyTestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void handleUnreadableBody_enum에없는값_400과필드이름반환() throws Exception {
        mockMvc.perform(put("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gender\": \"FEMALE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fields.gender").value("허용되지 않는 값이에요."));
    }

    @Test
    void handleUnreadableBody_깨진JSON_400반환() throws Exception {
        mockMvc.perform(put("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gender\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
    }

    @Test
    void handleUnreadableBody_정상값_200반환() throws Exception {
        mockMvc.perform(put("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gender\": \"F\"}"))
                .andExpect(status().isOk());
    }

    /** 프로필 수정 요청처럼 enum 필드를 가진 본문을 받는 테스트 전용 컨트롤러. */
    @RestController
    static class BodyTestController {

        record Body(Gender gender) {
        }

        @PutMapping("/test/body")
        String update(@RequestBody Body body) {
            return "ok";
        }
    }
}
// 이 테스트의 역할: 본문 역직렬화 실패(잘못된 enum, 깨진 JSON)가 500이 아니라 VALIDATION_FAILED 400으로 응답되는지 고정한다.
// 실제 프로필 API와 같은 Gender enum을 써서 2026-11에 확인한 500 응답 재현 경로를 그대로 검증한다.

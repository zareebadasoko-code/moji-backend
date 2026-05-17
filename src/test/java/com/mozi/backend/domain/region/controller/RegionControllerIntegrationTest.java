package com.mozi.backend.domain.region.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Region API 통합 테스트.
 *
 * Step 1 시점에는 시드 데이터가 비어 있어 응답은 빈 배열 형태. 본 테스트의 목적은
 * 엔드포인트가 200으로 동작하고, SecurityConfig permitAll 변경 덕에 비로그인으로도
 * 접근 가능한지 확인하는 것이다. 실데이터 검증은 Step 8 시드 적재 후 별도 진행.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RegionControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;

    /**
     * GET /api/regions — 시드 적재 전이므로 빈 그룹 배열 응답.
     */
    @Test
    void getRegions_빈DB_빈배열응답_200() throws Exception {
        mockMvc.perform(get("/api/regions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    /**
     * GET /api/regions?sido=11 — 특정 시도 평면 응답, 시드 전이라 빈 배열.
     */
    @Test
    void getRegions_sido쿼리_빈배열응답_200() throws Exception {
        mockMvc.perform(get("/api/regions").param("sido", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    /**
     * 비로그인 접근 가능 — Authorization 헤더 없이 200 응답.
     * SecurityConfig의 permitAll 화이트리스트에 /api/regions 등록 여부 검증.
     */
    @Test
    void getRegions_비로그인_접근가능() throws Exception {
        mockMvc.perform(get("/api/regions"))
                .andExpect(status().isOk());
    }
}
// 이 테스트의 역할: Region API의 라우팅·보안 정책·응답 포맷이 정상 동작하는지 통합 검증.
// Step 1 시점에 시드가 비어 있어도 빈 배열 응답이 자연스럽게 나오는지가 핵심.

package com.wjlogistics.backend.shared.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SystemControllerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SystemController())
                .build();
    }

    @Test
    void shouldReturnSystemInformation() throws Exception {

        mockMvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application")
                        .value("WJ LOGISTICS"))
                .andExpect(jsonPath("$.description")
                        .value("Intelligent Transport Solutions"))
                .andExpect(jsonPath("$.version")
                        .value("0.0.1-SNAPSHOT"));
    }

    @Test
    void shouldReturnNotFoundForInvalidEndpoint() throws Exception {

        mockMvc.perform(get("/api/v1/system/invalid"))
                .andExpect(status().isNotFound());
    }
}

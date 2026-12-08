package br.com.mundi.search;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SearchApiTest {
    @Autowired
    MockMvc mvc;

    @Test
    void validatesInputBeforeCrawling() throws Exception {
        mvc.perform(post("/api/v1/search").contentType("application/json").content("{\"subject\":\"\",\"topic\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsExpiredAndEmptyPdfSelections() throws Exception {
        mvc.perform(post("/api/v1/exams/pdf").contentType("application/json")
                .content("{\"subject\":\"Matemática\",\"topic\":\"Frações\",\"exerciseIds\":[\"missing\"]}"))
                .andExpect(status().isGone());
        mvc.perform(post("/api/v1/exams/pdf").contentType("application/json")
                .content("{\"subject\":\"Matemática\",\"topic\":\"Frações\",\"exerciseIds\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsConfiguredSubjects() throws Exception {
        mvc.perform(get("/api/v1/subjects")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5));
    }
}

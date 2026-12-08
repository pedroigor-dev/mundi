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

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "{}", "null", "[]", "true", "{broken",
            "{\"subject\":null,\"topic\":\"frações\"}",
            "{\"subject\":\"Matemática\",\"topic\":null}",
            "{\"subject\":\" \",\"topic\":\"frações\"}",
            "{\"subject\":\"Matemática\",\"topic\":\" \"}",
            "{\"subject\":\"Matemática\",\"topic\":{}}",
            "{\"subject\":[],\"topic\":\"frações\"}",
            "{\"subject\":\"Matemática\",\"topic\":\"12345\"}",
            "{\"subject\":123,\"topic\":456}",
            "{\"subject\":\"Matemática\",\"topic\":\"!!!\"}",
            "{\"subject\":\"Matemática\",\"topic\":\"😀\"}",
            "{\"subject\":\"Matemática\",\"topic\":\"de sobre para\"}"
    })
    void rejectsMalformedAndMeaninglessSearches(String json) throws Exception {
        mvc.perform(post("/api/v1/search").contentType("application/json").content(json))
                .andExpect(status().isBadRequest());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "{}", "null", "[]", "{broken",
            "{\"subject\":\"Math\",\"topic\":\"Test\",\"exerciseIds\":null}",
            "{\"subject\":\"Math\",\"topic\":\"Test\",\"exerciseIds\":[null]}",
            "{\"subject\":\"Math\",\"topic\":\"Test\",\"exerciseIds\":[\" \"]}",
            "{\"subject\":\"Math\",\"topic\":\"Test\",\"exerciseIds\":[\"same\",\"same\"]}",
            "{\"subject\":\"Math\",\"topic\":\"Test\",\"exerciseIds\":\"wrong-type\"}"
    })
    void rejectsMalformedPdfRequests(String json) throws Exception {
        mvc.perform(post("/api/v1/exams/pdf").contentType("application/json").content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOversizedFieldsAndUnsupportedHttpMethods() throws Exception {
        mvc.perform(post("/api/v1/search").contentType("application/json")
                .content("{\"subject\":\"" + "a".repeat(81) + "\",\"topic\":\"frações\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/search").contentType("application/json")
                .content("{\"subject\":\"Math\",\"topic\":\"" + "a".repeat(121) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/search")).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/v1/search").contentType("text/plain").content("frações"))
                .andExpect(status().isUnsupportedMediaType());
        String ids = java.util.stream.IntStream.range(0, 21).mapToObj(i -> "\"id" + i + "\"")
                .collect(java.util.stream.Collectors.joining(","));
        mvc.perform(post("/api/v1/exams/pdf").contentType("application/json")
                .content("{\"subject\":\"Math\",\"topic\":\"Test\",\"exerciseIds\":[" + ids + "]}"))
                .andExpect(status().isBadRequest());
    }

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
        mvc.perform(get("/api/v1/subjects")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(13));
    }
}

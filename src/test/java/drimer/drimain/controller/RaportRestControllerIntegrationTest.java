package drimer.drimain.controller;

import drimer.drimain.model.Raport;
import drimer.drimain.model.enums.RaportStatus;
import drimer.drimain.repository.RaportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.flyway.enabled=false"
})
class RaportRestControllerIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RaportRepository raportRepository;

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void createRaport_acceptsFlexibleTime_returns201() throws Exception {
        String today = java.time.LocalDate.now().toString();
        String body = "{" +
                "\"typNaprawy\":\"Test z MockMvc\"," +
                "\"opis\":\"Dodany przez test\"," +
                "\"dataNaprawy\":\"" + today + "\"," +
                "\"czasOd\":\"8:00\"," +
                "\"czasDo\":\"10:15\"" +
                "}";

        mockMvc.perform(post("/api/raporty")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.typNaprawy").value("Test z MockMvc"))
                .andExpect(jsonPath("$.czasOd").value("08:00"))
                .andExpect(jsonPath("$.czasDo").value("10:15"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void createRaport_withInvalidTime_returns400() throws Exception {
        String today = java.time.LocalDate.now().toString();
        String body = "{" +
                "\"typNaprawy\":\"Test invalid time\"," +
                "\"opis\":\"Dodany przez test\"," +
                "\"dataNaprawy\":\"" + today + "\"," +
                "\"czasOd\":\"invalid\"" +
                "}";

        mockMvc.perform(post("/api/raporty")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void listRaportow_withUnsupportedSort_returns200() throws Exception {
        mockMvc.perform(get("/api/raporty")
                        .param("sort", "__invalidField:asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void listRaportow_hidesPhotosPayloadEvenWhenStored() throws Exception {
        String marker = "oom-regression-" + System.nanoTime();
        Raport raport = new Raport();
        raport.setTypNaprawy("Test OOM");
        raport.setOpis(marker);
        raport.setStatus(RaportStatus.NOWY);
        raport.setDataNaprawy(java.time.LocalDate.now());
        raport.getZdjecia().add("inline:test-photo.jpg:image/jpeg;base64,ZmFrZS1pbWFnZS1ieXRlcw==");
        Raport saved = raportRepository.save(raport);

        mockMvc.perform(get("/api/raporty")
                        .param("q", marker)
                        .param("size", "5")
                        .param("sort", "id:desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(saved.getId().intValue()))
                .andExpect(jsonPath("$.content[0].attachmentsCount").value(1))
                .andExpect(jsonPath("$.content[0].zdjecia").isArray())
                .andExpect(jsonPath("$.content[0].zdjecia").isEmpty());
    }
}

package cn.edu.henu.hdqn;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
    "app.auto-create-admin=false",
    "spring.datasource.url=jdbc:h2:mem:hdqn_setup;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "app.data-dir=${java.io.tmpdir}/hdqn-setup-test-data",
    "app.upload-dir=${java.io.tmpdir}/hdqn-setup-test-uploads"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SetupAndOpsIntegrationTest {

  @Autowired
  private MockMvc mvc;

  @Autowired
  private ObjectMapper mapper;

  @Test
  void firstRunSetupWizardSettingsBackupRestoreAndDbTest() throws Exception {
    // 1. Fresh DB with auto-create-admin=false requires setup
    mvc.perform(get("/api/v1/setup/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.setupRequired").value(true));

    // 2. Complete setup wizard
    String setupBody = mapper.writeValueAsString(Map.ofEntries(
        Map.entry("adminUsername", "owner_admin"),
        Map.entry("adminDisplayName", "平台负责人"),
        Map.entry("adminPassword", "StrongPass2026!"),
        Map.entry("siteName", "测试融媒体平台"),
        Map.entry("siteShortName", "测试平台"),
        Map.entry("siteSubtitle", "TEST PLATFORM"),
        Map.entry("siteFooter", "© 测试融媒体中心"),
        Map.entry("defaultTheme", "light"),
        Map.entry("sessionDays", 14),
        Map.entry("cookieSecure", "never"),
        Map.entry("enabledSystems", java.util.List.of("ledger", "equipment", "weekly")),
        Map.entry("seedDefaultDicts", true),
        Map.entry("createInitialIssue", true),
        Map.entry("initialWeekLabel", "第1周"),
        Map.entry("initialDateRange", "3.1—3.7")));

    MvcResult setupRes = mvc.perform(post("/api/v1/setup/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content(setupBody))
        .andExpect(status().isOk())
        .andExpect(cookie().exists("hdqn_session"))
        .andExpect(jsonPath("$.data.username").value("owner_admin"))
        .andExpect(jsonPath("$.data.superAdmin").value(true))
        .andReturn();
    Cookie adminCookie = setupRes.getResponse().getCookie("hdqn_session");

    // 3. Second setup attempt must be rejected with 403
    mvc.perform(post("/api/v1/setup/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content(setupBody))
        .andExpect(status().isForbidden());

    // 4. Status now reports setupRequired=false and custom branding
    mvc.perform(get("/api/v1/setup/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.setupRequired").value(false))
        .andExpect(jsonPath("$.data.siteName").value("测试融媒体平台"))
        .andExpect(jsonPath("$.data.defaultTheme").value("light"));

    // 5. Ops info works for super admin
    mvc.perform(get("/api/v1/system/ops/info").cookie(adminCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.database.engine").value("H2"))
        .andExpect(jsonPath("$.data.database.totalRows", greaterThan(10)));

    // 6. Create backup before changing site settings
    MvcResult backupRes = mvc.perform(post("/api/v1/system/ops/backups")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of("label", "init-snap", "includeUploads", false))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalRows", greaterThan(10)))
        .andReturn();
    JsonNode backupNode = mapper.readTree(backupRes.getResponse().getContentAsString()).path("data");
    String backupFile = backupNode.path("filename").asText();

    // List & download backup ZIP
    mvc.perform(get("/api/v1/system/ops/backups").cookie(adminCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data", hasSize(greaterThan(0))));
    mvc.perform(get("/api/v1/system/ops/backups/" + backupFile).cookie(adminCookie))
        .andExpect(status().isOk());

    // 7. Update site settings
    mvc.perform(put("/api/v1/system/ops/settings")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "siteName", "已修改名称",
                "siteShortName", "修改后",
                "siteSubtitle", "UPDATED",
                "siteFooter", "© Updated",
                "defaultTheme", "dark",
                "sessionDays", 7,
                "cookieSecure", "never"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.siteName").value("已修改名称"));

    // 8. Restore backup & verify original siteName comes back
    mvc.perform(post("/api/v1/system/ops/backups/" + backupFile + "/restore").cookie(adminCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restoredRows", greaterThan(10)))
        .andExpect(jsonPath("$.data.safetyBackupFile").isNotEmpty());

    mvc.perform(get("/api/v1/setup/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.siteName").value("测试融媒体平台"));

    // 9. DB test returns graceful reachable=false for unreachable MySQL port
    mvc.perform(post("/api/v1/system/ops/db/test")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "host", "127.0.0.1",
                "port", 59999,
                "dbName", "hdqn_target",
                "username", "root",
                "password", "wrong",
                "useSsl", false,
                "migrateData", false))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reachable").value(false));

    // 10. Semester calendar & expiration reminder + on/off toggle
    mvc.perform(put("/api/v1/system/ops/semester")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "semesterName", "2024-2025学年第一学期",
                "startDate", "2024-09-02",
                "totalWeeks", 18,
                "reminderEnabled", true,
                "reminderLeadDays", 7))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.state").value("expired"))
        .andExpect(jsonPath("$.data.shouldRemind").value(true));

    mvc.perform(put("/api/v1/system/ops/semester/reminder")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"enabled\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reminderEnabled").value(false))
        .andExpect(jsonPath("$.data.shouldRemind").value(false));

    String activeStart = java.time.LocalDate.now().minusDays(10).toString();
    mvc.perform(put("/api/v1/system/ops/semester")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "semesterName", "当前测试学期",
                "startDate", activeStart,
                "totalWeeks", 18,
                "reminderEnabled", true,
                "reminderLeadDays", 7))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.state").value("active"))
        .andExpect(jsonPath("$.data.currentWeek").value(2))
        .andExpect(jsonPath("$.data.currentWeekLabel").value("第2周"))
        .andExpect(jsonPath("$.data.shouldRemind").value(false));
  }
}

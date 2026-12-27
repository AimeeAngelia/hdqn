package cn.edu.henu.hdqn;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class SqliteIntegrationTest {

  private static Path tempDir;

  @DynamicPropertySource
  static void registerProps(DynamicPropertyRegistry registry) throws IOException {
    tempDir = Files.createTempDirectory("hdqn-sqlite-test-");
    Path dbFile = tempDir.resolve("hdqn-test.db");
    registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + dbFile);
    registry.add("spring.datasource.driver-class-name", () -> "org.sqlite.JDBC");
    registry.add("spring.datasource.username", () -> "");
    registry.add("spring.datasource.password", () -> "");
    registry.add("app.auto-create-admin", () -> "false");
    registry.add("app.data-dir", () -> tempDir.resolve("data").toString());
    registry.add("app.upload-dir", () -> tempDir.resolve("uploads").toString());
    registry.add("app.cookie-secure", () -> "never");
    registry.add("app.secret", () -> "sqlite-test-secret-key-2026");
  }

  @Autowired
  private MockMvc mvc;

  @Autowired
  private ObjectMapper mapper;

  @Test
  void sqliteFullWorkflowSetupCrudExportBackupRestoreAndDbTest() throws Exception {
    // 1. Fresh SQLite requires setup
    mvc.perform(get("/api/v1/setup/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.setupRequired").value(true));

    // 2. Complete setup wizard
    String setupBody = mapper.writeValueAsString(Map.ofEntries(
        Map.entry("adminUsername", "sqlite_admin"),
        Map.entry("adminDisplayName", "SQLite 管理员"),
        Map.entry("adminPassword", "SqlitePass2026!"),
        Map.entry("siteName", "SQLite 测试平台"),
        Map.entry("siteShortName", "测试台"),
        Map.entry("siteSubtitle", "SQLITE TEST"),
        Map.entry("siteFooter", "© SQLite Test"),
        Map.entry("defaultTheme", "light"),
        Map.entry("sessionDays", 7),
        Map.entry("cookieSecure", "never"),
        Map.entry("enabledSystems", List.of("ledger", "equipment", "weekly")),
        Map.entry("seedDefaultDicts", true),
        Map.entry("createInitialIssue", true),
        Map.entry("initialWeekLabel", "第1周"),
        Map.entry("initialDateRange", "1.1—1.7")));

    MvcResult setupRes = mvc.perform(post("/api/v1/setup/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content(setupBody))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.username").value("sqlite_admin"))
        .andReturn();
    Cookie cookie = setupRes.getResponse().getCookie("hdqn_session");

    // Duplicate setup rejected
    mvc.perform(post("/api/v1/setup/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content(setupBody))
        .andExpect(status().isForbidden());

    // 3. Ledger article create + CONCAT person search + stats
    mvc.perform(post("/api/v1/ledger/articles")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "title", "SQLite 推文测试",
                "status", "published",
                "url", "https://mp.weixin.qq.com/s/sqlite-test",
                "publisher", "张三",
                "publishDate", "2026-12-27"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.item.id", greaterThan(0)));

    mvc.perform(get("/api/v1/ledger/articles?person=张三&month=2026-12").cookie(cookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items", hasSize(1)));

    // 4. Equipment device create + borrow + return
    MvcResult devRes = mvc.perform(post("/api/v1/equipment/devices")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "code", "EQ-SQL-001",
                "name", "测试相机",
                "status", "available"))))
        .andExpect(status().isOk())
        .andReturn();
    long deviceId = mapper.readTree(devRes.getResponse().getContentAsString()).path("data").path("id").asLong();

    MvcResult borrowRes = mvc.perform(post("/api/v1/equipment/borrows")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "deviceId", deviceId,
                "purpose", "SQLite 借还测试",
                "expectedReturnDate", "2026-12-30"))))
        .andExpect(status().isOk())
        .andReturn();
    long borrowId = mapper.readTree(borrowRes.getResponse().getContentAsString()).path("data").path("id").asLong();

    mvc.perform(post("/api/v1/equipment/borrows/" + borrowId + "/return")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of("conditionIn", "good", "returnNote", "完好归还"))))
        .andExpect(status().isOk());

    // 5. Weekly activity create + export-query
    MvcResult issuesRes = mvc.perform(get("/api/v1/weekly/issues").cookie(cookie))
        .andExpect(status().isOk())
        .andReturn();
    long issueId = mapper.readTree(issuesRes.getResponse().getContentAsString()).path("data").get(0).path("id").asLong();

    mvc.perform(post("/api/v1/weekly/activities")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.ofEntries(
                Map.entry("issueId", issueId),
                Map.entry("level", "school"),
                Map.entry("unitName", "办公室"),
                Map.entry("title", "SQLite 活动测试"),
                Map.entry("theme", "主题"),
                Map.entry("activityDate", "2026-12-28"),
                Map.entry("startTime", "14:00"),
                Map.entry("campuses", List.of("明伦校区")),
                Map.entry("locationDetail", "礼堂"),
                Map.entry("hostUnit", "校团委"),
                Map.entry("organizerUnit", "办公室"),
                Map.entry("highlights", "精彩活动"),
                Map.entry("audienceTags", List.of("全体师生")),
                Map.entry("signupMode", "none"),
                Map.entry("contactName", "李四"),
                Map.entry("contactPhone", "13800000000")))))
        .andExpect(status().isOk());

    mvc.perform(post("/api/v1/weekly/activities/export-query")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data", hasSize(1)));

    // 6. Ops info detects SQLite engine and real file size
    mvc.perform(get("/api/v1/system/ops/info").cookie(cookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.database.engine").value("SQLite"))
        .andExpect(jsonPath("$.data.database.databaseSizeBytes", greaterThan(0)));

    // 7. Backup -> modify setting -> restore -> verify restored
    MvcResult backupRes = mvc.perform(post("/api/v1/system/ops/backups")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of("label", "sqlite-snap", "includeUploads", false))))
        .andExpect(status().isOk())
        .andReturn();
    JsonNode backupData = mapper.readTree(backupRes.getResponse().getContentAsString()).path("data");
    String backupFile = backupData.path("filename").asText();

    mvc.perform(put("/api/v1/system/ops/settings")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "siteName", "已修改名称",
                "siteShortName", "改",
                "siteSubtitle", "MOD",
                "siteFooter", "© Mod",
                "defaultTheme", "dark",
                "sessionDays", 5,
                "cookieSecure", "never"))))
        .andExpect(status().isOk());

    mvc.perform(post("/api/v1/system/ops/backups/" + backupFile + "/restore").cookie(cookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restoredRows", greaterThan(10)));

    mvc.perform(get("/api/v1/setup/status"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.siteName").value("SQLite 测试平台"));

    // 8. Test SQLite connection endpoint
    Path probePath = tempDir.resolve("probe.db");
    mvc.perform(post("/api/v1/system/ops/db/test")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of(
                "dbType", "sqlite",
                "sqlitePath", probePath.toString(),
                "migrateData", false))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reachable").value(true));
  }
}

package cn.edu.henu.hdqn;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WeeklyWorkflowIntegrationTest {

  private static final byte[] ONE_PIXEL_PNG = new byte[] {
      (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
      0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
      0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
      0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89,
      0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
      0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00, 0x01,
      0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45,
      0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82
  };

  @Autowired
  private MockMvc mvc;

  @Autowired
  private ObjectMapper mapper;

  @Test
  void weeklyIsolationReviewUploadAndCrossSystemProtectionWork() throws Exception {
    Cookie superCookie = login("admin", "TestAdminPassword1");

    // 确认默认字典已初始化
    mvc.perform(get("/api/v1/system/dicts/committeeUnits").cookie(superCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(5));
    mvc.perform(get("/api/v1/system/dicts/colleges").cookie(superCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(36));

    // 创建各类周历角色 + 1 个台账成员
    createUser(superCookie,
        "{\"username\":\"wk_admin\",\"displayName\":\"周历管\",\"password\":\"pass1234\",\"systemRoles\":{\"weekly\":\"admin\"}}");
    createUser(superCookie,
        "{\"username\":\"wk_editor\",\"displayName\":\"审核员\",\"password\":\"pass1234\",\"systemRoles\":{\"weekly\":\"editor\"}}");
    createUser(superCookie,
        "{\"username\":\"wk_dept\",\"displayName\":\"部门报送\",\"password\":\"pass1234\",\"systemRoles\":{\"weekly\":\"dept_reporter\"},\"defaultUnitType\":\"school\",\"defaultUnitId\":1}");
    createUser(superCookie,
        "{\"username\":\"wk_col\",\"displayName\":\"学院报送\",\"password\":\"pass1234\",\"systemRoles\":{\"weekly\":\"college_reporter\"},\"defaultUnitType\":\"college\",\"defaultUnitId\":1}");
    createUser(superCookie,
        "{\"username\":\"wk_ledger_only\",\"displayName\":\"台账外人\",\"password\":\"pass1234\",\"systemRoles\":{\"ledger\":\"member\"}}");

    Cookie wkAdmin = login("wk_admin", "pass1234");
    Cookie wkEditor = login("wk_editor", "pass1234");
    Cookie wkDept = login("wk_dept", "pass1234");
    Cookie wkCol = login("wk_col", "pass1234");
    Cookie ledgerOnly = login("wk_ledger_only", "pass1234");

    // 跨系统隔离：台账成员不可访问周历接口
    mvc.perform(get("/api/v1/weekly/issues").cookie(ledgerOnly)).andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/weekly/dashboard").cookie(ledgerOnly)).andExpect(status().isForbidden());

    // 管理员创建新期次
    long issueId = mapper.readTree(
        mvc.perform(post("/api/v1/weekly/issues")
                .cookie(wkAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekLabel\":\"第16周\",\"dateRange\":\"12.14—12.20\",\"status\":\"collecting\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("collecting"))
            .andReturn().getResponse().getContentAsString())
        .path("data").path("id").asLong();

    // 审核员上传海报成功；上传非法文本文件被拒
    MockMultipartFile pngFile = new MockMultipartFile("file", "poster.png", "image/png", ONE_PIXEL_PNG);
    long fileId = mapper.readTree(
        mvc.perform(multipart("/api/v1/weekly/files").file(pngFile).cookie(wkDept))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.url").isNotEmpty())
            .andReturn().getResponse().getContentAsString())
        .path("data").path("id").asLong();

    mvc.perform(get("/api/v1/weekly/files/" + fileId).cookie(wkEditor))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG));

    MockMultipartFile txtFile = new MockMultipartFile("file", "evil.txt", "text/plain",
        "not-an-image".getBytes(StandardCharsets.UTF_8));
    mvc.perform(multipart("/api/v1/weekly/files").file(txtFile).cookie(wkDept))
        .andExpect(status().isBadRequest());

    // 部门填报员不能填报院级活动
    mvc.perform(post("/api/v1/weekly/activities")
            .cookie(wkDept)
            .contentType(MediaType.APPLICATION_JSON)
            .content(activityJson(issueId, "college", 1L, "历史文化学院", "越权院级", fileId)))
        .andExpect(status().isForbidden());

    // 学院填报员不能填报校级活动
    mvc.perform(post("/api/v1/weekly/activities")
            .cookie(wkCol)
            .contentType(MediaType.APPLICATION_JSON)
            .content(activityJson(issueId, "school", 1L, "组织部", "越权校级", fileId)))
        .andExpect(status().isForbidden());

    // 部门填报员正常提交校级活动（书名号自动剥离）
    long deptActId = mapper.readTree(
        mvc.perform(post("/api/v1/weekly/activities")
                .cookie(wkDept)
                .contentType(MediaType.APPLICATION_JSON)
                .content(activityJson(issueId, "school", 1L, "组织部", "《青年马克思主义者宣讲会》", fileId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("青年马克思主义者宣讲会"))
            .andExpect(jsonPath("$.data.status").value("pending"))
            .andReturn().getResponse().getContentAsString())
        .path("data").path("id").asLong();

    // 学院填报员正常提交院级活动
    long colActId = mapper.readTree(
        mvc.perform(post("/api/v1/weekly/activities")
                .cookie(wkCol)
                .contentType(MediaType.APPLICATION_JSON)
                .content(activityJson(issueId, "college", 1L, "历史文化学院", "明伦文化讲坛", fileId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.level").value("college"))
            .andReturn().getResponse().getContentAsString())
        .path("data").path("id").asLong();

    // 数据隔离：部门填报员仅见自己活动，不可看/改/删学院活动
    mvc.perform(get("/api/v1/weekly/activities?issueId=" + issueId).cookie(wkDept))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.items[0].id").value(deptActId));
    mvc.perform(get("/api/v1/weekly/activities/" + colActId).cookie(wkDept))
        .andExpect(status().isForbidden());
    mvc.perform(put("/api/v1/weekly/activities/" + colActId)
            .cookie(wkDept)
            .contentType(MediaType.APPLICATION_JSON)
            .content(activityJson(issueId, "school", 1L, "组织部", "篡改", fileId)))
        .andExpect(status().isForbidden());
    mvc.perform(delete("/api/v1/weekly/activities/" + colActId).cookie(wkDept))
        .andExpect(status().isForbidden());

    // 填报员不可自行审核
    mvc.perform(post("/api/v1/weekly/activities/" + deptActId + "/review")
            .cookie(wkDept)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"approve\"}"))
        .andExpect(status().isForbidden());

    // 审核员驳回 → 部门修改重提 → 审核员通过 → 通过后部门不可自行修改
    mvc.perform(post("/api/v1/weekly/activities/" + deptActId + "/review")
            .cookie(wkEditor)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"reject\",\"reviewComment\":\"请补充具体楼栋教室\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("rejected"));

    mvc.perform(put("/api/v1/weekly/activities/" + deptActId)
            .cookie(wkDept)
            .contentType(MediaType.APPLICATION_JSON)
            .content(activityJson(issueId, "school", 1L, "组织部", "青年马克思主义者宣讲会", fileId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending"));

    mvc.perform(post("/api/v1/weekly/activities/" + deptActId + "/review")
            .cookie(wkEditor)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"approve\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("approved"));

    mvc.perform(put("/api/v1/weekly/activities/" + deptActId)
            .cookie(wkDept)
            .contentType(MediaType.APPLICATION_JSON)
            .content(activityJson(issueId, "school", 1L, "组织部", "再次修改", fileId)))
        .andExpect(status().isForbidden());

    // 排序与看板
    mvc.perform(post("/api/v1/weekly/activities/reorder")
            .cookie(wkEditor)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"issueId\":" + issueId + ",\"orderedIds\":[" + colActId + "," + deptActId + "]}"))
        .andExpect(status().isOk());

    JsonNode dash = mapper.readTree(
        mvc.perform(get("/api/v1/weekly/dashboard?issueId=" + issueId).cookie(wkEditor))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).path("data");
    org.junit.jupiter.api.Assertions.assertEquals(2L, dash.path("totals").path("totalActivities").asLong());
    org.junit.jupiter.api.Assertions.assertEquals(1L, dash.path("totals").path("participatingSchoolUnits").asLong());
    org.junit.jupiter.api.Assertions.assertEquals(1L, dash.path("totals").path("participatingCollegeUnits").asLong());
    org.junit.jupiter.api.Assertions.assertEquals(1, dash.path("schoolUnitStats").size());
    org.junit.jupiter.api.Assertions.assertEquals(1, dash.path("collegeUnitStats").size());

    // 普通填报员看板不返回全校单位统计
    mvc.perform(get("/api/v1/weekly/dashboard?issueId=" + issueId).cookie(wkDept))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.schoolUnitStats.length()").value(0));

    // 复杂条件导出查询：审核员按多条件过滤
    mvc.perform(post("/api/v1/weekly/activities/export-query")
            .cookie(wkEditor)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"issueIds\":[" + issueId + "],\"levels\":[\"school\"],\"statuses\":[\"approved\"],"
                + "\"campuses\":[\"明伦校区\",\"金明校区\"],\"campusMatchAll\":true,"
                + "\"dateFrom\":\"2026-12-15\",\"dateTo\":\"2026-12-17\","
                + "\"signupModes\":[\"required\"],\"hasSpeaker\":true,\"hasPoster\":true,\"sortBy\":\"date_asc\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(1))
        .andExpect(jsonPath("$.data[0].id").value(deptActId));

    // 条件导出数据隔离：普通填报员即使不传条件也仅能导出本人记录
    mvc.perform(post("/api/v1/weekly/activities/export-query")
            .cookie(wkDept)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"issueIds\":[" + issueId + "]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(1))
        .andExpect(jsonPath("$.data[0].id").value(deptActId));

    // 批量导入与周历审计日志
    mvc.perform(post("/api/v1/weekly/activities/import")
            .cookie(wkEditor)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"issueId\":" + issueId + ",\"items\":["
                + activityJson(issueId, "school", 2L, "科创部", "创新创业分享会", fileId) + "]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.inserted").value(1));

    mvc.perform(get("/api/v1/system/logs?scope=weekly").cookie(wkEditor)).andExpect(status().isOk());
    mvc.perform(get("/api/v1/system/logs?scope=weekly").cookie(wkDept)).andExpect(status().isForbidden());
  }

  private String activityJson(long issueId, String level, long unitId, String unitName, String title, long fileId) {
    return """
        {
          "issueId": %d,
          "level": "%s",
          "unitId": %d,
          "unitName": "%s",
          "title": "%s",
          "theme": "凝聚青春力量，共赴校园之约",
          "activityDate": "2026-12-16",
          "startTime": "19:00",
          "endTime": "21:00",
          "campuses": ["明伦校区", "金明校区"],
          "locationDetail": "金明校区曾宪梓二楼报告厅",
          "hostUnit": "共青团河南大学委员会",
          "organizerUnit": "%s",
          "highlights": "特邀优秀青年代表面对面分享成长经验，现场互动好礼相送。",
          "hasSpeaker": true,
          "speakers": [{"name": "张老师", "title": "教授", "bio": "青年发展研究学者"}],
          "audienceTags": ["全校师生"],
          "signupMode": "required",
          "signupChannel": "通过河大青年微信公众号回复关键词报名",
          "signupDeadline": "12月15日18:00",
          "posters": [{"fileId": %d, "orientation": "portrait", "allowArticleUse": true}],
          "contactName": "李同学",
          "contactPhone": "13800000001",
          "saveAsDraft": false
        }
        """.formatted(issueId, level, unitId, unitName, title, unitName, fileId);
  }

  private Cookie login(String username, String password) throws Exception {
    return mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("hdqn_session");
  }

  private void createUser(Cookie cookie, String json) throws Exception {
    mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json))
        .andExpect(status().isOk());
  }
}

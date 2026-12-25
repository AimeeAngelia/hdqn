package cn.edu.henu.hdqn;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LedgerWorkflowIntegrationTest {

  @Autowired
  private MockMvc mvc;

  @Autowired
  private ObjectMapper mapper;

  @Test
  void unidirectionalPlanLinkCascadeAndOwnershipRulesWork() throws Exception {
    Cookie superCookie = login("admin", "TestAdminPassword1");
    String today = LocalDate.now().toString();
    String month = today.substring(0, 7);

    createLedgerUser(superCookie, "ledger_admin_t", "台账管理员", "admin");
    createLedgerUser(superCookie, "ledger_u1", "作者甲", "member");
    createLedgerUser(superCookie, "ledger_u2", "作者乙", "member");
    Cookie ledAdmin = login("ledger_admin_t", "pass1234");
    Cookie u1 = login("ledger_u1", "pass1234");
    Cookie u2 = login("ledger_u2", "pass1234");

    // 计划分类字典已自动注入 /ledger/meta
    mvc.perform(get("/api/v1/ledger/meta").cookie(u1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.categories.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(6)));

    String planResp = mvc.perform(post("/api/v1/ledger/plans")
            .cookie(ledAdmin)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"plannedDate\":\"" + today + "\",\"title\":\"《河大青年》测试专题\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    long planId = mapper.readTree(planResp).path("data").path("id").asLong();

    String articleResp = mvc.perform(post("/api/v1/ledger/articles")
            .cookie(u1)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"河大青年测试专题\",\"status\":\"published\",\"url\":\"https://mp.weixin.qq.com/s/test\",\"publishDate\":\"" + today + "\",\"typesetter\":\"张三,李四\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.linkedPlan.id").value(planId))
        .andReturn().getResponse().getContentAsString();
    long articleId = mapper.readTree(articleResp).path("data").path("item").path("id").asLong();

    mvc.perform(get("/api/v1/ledger/plans").param("month", month).param("state", "done").cookie(u1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items[0].id").value(planId))
        .andExpect(jsonPath("$.data.items[0].state").value("done"));

    // 重名拦截
    mvc.perform(post("/api/v1/ledger/articles")
            .cookie(u2)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"河大青年·测试专题\",\"status\":\"draft\"}"))
        .andExpect(status().isConflict());

    // 普通成员不可改删他人推文
    mvc.perform(put("/api/v1/ledger/articles/" + articleId)
            .cookie(u2)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"越权修改\",\"status\":\"draft\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(delete("/api/v1/ledger/articles/" + articleId).cookie(u2))
        .andExpect(status().isForbidden());

    // 普通成员可新增并删除自己的推文
    long ownId = mapper.readTree(
        mvc.perform(post("/api/v1/ledger/articles")
                .cookie(u2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"作者乙自己的推文\",\"status\":\"draft\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString())
        .path("data").path("item").path("id").asLong();
    mvc.perform(delete("/api/v1/ledger/articles/" + ownId).cookie(u2))
        .andExpect(status().isOk());

    // 工作概览统计
    String statsResp = mvc.perform(get("/api/v1/ledger/stats").param("month", month).cookie(u1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.publishedCount").value(1))
        .andExpect(jsonPath("$.data.minePublished").value(1))
        .andReturn().getResponse().getContentAsString();
    JsonNode byPerson = mapper.readTree(statsResp).path("data").path("byPerson");
    Assertions.assertTrue(byPerson.size() >= 2);

    // 验证台账管理员删除计划时，单向外键 ON DELETE SET NULL 自动解除关联推文的 planId
    mvc.perform(delete("/api/v1/ledger/plans/" + planId).cookie(ledAdmin))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/ledger/articles").param("month", month).cookie(u1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items[0].planId").value(org.hamcrest.Matchers.nullValue()));
  }

  private Cookie login(String username, String password) throws Exception {
    return mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("hdqn_session");
  }

  private void createLedgerUser(Cookie superCookie, String username, String name, String role) throws Exception {
    mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(superCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"displayName\":\"" + name
                + "\",\"password\":\"pass1234\",\"systemRoles\":{\"ledger\":\"" + role + "\"}}"))
        .andExpect(status().isOk());
  }
}

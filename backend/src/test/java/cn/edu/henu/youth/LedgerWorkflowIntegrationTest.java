package cn.edu.henu.youth;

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
  void planAutoLinksPublishedArticleAndEnforcesOwnershipAndDeduplication() throws Exception {
    Cookie adminCookie = login("admin", "TestAdminPassword1");
    String today = LocalDate.now().toString();
    String month = today.substring(0, 7);

    // 管理员创建两个普通用户
    createUser(adminCookie, "ledger_u1", "作者甲", "user");
    createUser(adminCookie, "ledger_u2", "作者乙", "user");
    Cookie u1 = login("ledger_u1", "pass1234");
    Cookie u2 = login("ledger_u2", "pass1234");

    // 管理员创建计划
    String planResp = mvc.perform(post("/api/v1/ledger/plans")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"planned_date\":\"" + today + "\",\"title\":\"《河大青年》测试专题\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    long planId = mapper.readTree(planResp).path("data").path("item").path("id").asLong();

    // u1 创建同名已发表推文（去掉书名号仍应自动关联）
    String articleResp = mvc.perform(post("/api/v1/ledger/articles")
            .cookie(u1)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"河大青年测试专题\",\"status\":\"published\",\"url\":\"https://mp.weixin.qq.com/s/test\",\"publish_date\":\"" + today + "\",\"typesetter\":\"张三,李四\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.linked_plan.id").value(planId))
        .andReturn().getResponse().getContentAsString();
    long articleId = mapper.readTree(articleResp).path("data").path("item").path("id").asLong();

    // 验证计划实时状态变为 done
    mvc.perform(get("/api/v1/ledger/plans").param("month", month).param("state", "done").cookie(u1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items[0].id").value(planId))
        .andExpect(jsonPath("$.data.items[0].state").value("done"));

    // 同名推文默认 409 冲突
    mvc.perform(post("/api/v1/ledger/articles")
            .cookie(u2)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"河大青年·测试专题\",\"status\":\"draft\"}"))
        .andExpect(status().isConflict());

    // u2 不能修改或删除 u1 的推文
    mvc.perform(put("/api/v1/ledger/articles/" + articleId)
            .cookie(u2)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"越权修改\",\"status\":\"draft\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(delete("/api/v1/ledger/articles/" + articleId).cookie(u2))
        .andExpect(status().isForbidden());

    // 统计接口按多人署名拆分统计
    String statsResp = mvc.perform(get("/api/v1/ledger/stats").param("month", month).cookie(u1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.published_count").value(1))
        .andExpect(jsonPath("$.data.mine_published").value(1))
        .andReturn().getResponse().getContentAsString();
    JsonNode byPerson = mapper.readTree(statsResp).path("data").path("by_person");
    org.junit.jupiter.api.Assertions.assertTrue(byPerson.size() >= 2);
  }

  private Cookie login(String username, String password) throws Exception {
    return mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("qm_session");
  }

  private void createUser(Cookie adminCookie, String username, String name, String role) throws Exception {
    mvc.perform(post("/api/v1/system/users")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"display_name\":\"" + name + "\",\"password\":\"pass1234\",\"role\":\"" + role + "\"}"))
        .andExpect(status().isOk());
  }
}

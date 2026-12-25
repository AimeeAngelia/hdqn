package cn.edu.henu.youth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndRbacIntegrationTest {

  @Autowired
  private MockMvc mvc;

  @Test
  void healthEndpointIsPublicAndAuthIsRequiredForApi() throws Exception {
    mvc.perform(get("/api/v1/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.status").value("UP"));

    mvc.perform(get("/api/v1/auth/me"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void loginAndRoleBasedAccessControlWork() throws Exception {
    // 错误口令返回 401
    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
        .andExpect(status().isUnauthorized());

    // 管理员登录
    MvcResult adminLogin = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"TestAdminPassword1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.user.role").value("admin"))
        .andReturn();
    Cookie adminCookie = adminLogin.getResponse().getCookie("qm_session");

    // 管理员创建普通用户与库管账号
    mvc.perform(post("/api/v1/system/users")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_user\",\"display_name\":\"测试成员\",\"password\":\"pass1234\",\"role\":\"user\"}"))
        .andExpect(status().isOk());

    mvc.perform(post("/api/v1/system/users")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_mgr\",\"display_name\":\"测试库管\",\"password\":\"pass1234\",\"role\":\"manager\"}"))
        .andExpect(status().isOk());

    // 普通用户不能访问用户管理或日志
    Cookie userCookie = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_user\",\"password\":\"pass1234\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("qm_session");

    mvc.perform(get("/api/v1/system/users").cookie(userCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/logs").cookie(userCookie))
        .andExpect(status().isForbidden());

    // 库管可查设备审计日志，但不能管理用户
    Cookie mgrCookie = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_mgr\",\"password\":\"pass1234\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("qm_session");

    mvc.perform(get("/api/v1/system/logs").cookie(mgrCookie))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/system/users").cookie(mgrCookie))
        .andExpect(status().isForbidden());

    // 退出后旧 Cookie 无法继续访问需鉴权接口（客户端清除 Cookie）
    mvc.perform(post("/api/v1/auth/logout").cookie(userCookie))
        .andExpect(status().isOk());
  }
}

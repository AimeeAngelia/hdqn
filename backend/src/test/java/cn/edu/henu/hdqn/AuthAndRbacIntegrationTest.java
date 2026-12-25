package cn.edu.henu.hdqn;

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
        .andExpect(jsonPath("$.data.status").value("UP"))
        .andExpect(jsonPath("$.data.service").value("hdqn-platform"));

    mvc.perform(get("/api/v1/auth/me"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void loginAndRoleBasedAccessControlWork() throws Exception {
    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
        .andExpect(status().isUnauthorized());

    MvcResult adminLogin = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"TestAdminPassword1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.role").value("admin"))
        .andReturn();
    Cookie adminCookie = adminLogin.getResponse().getCookie("hdqn_session");

    mvc.perform(post("/api/v1/system/users")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_user\",\"displayName\":\"测试成员\",\"password\":\"pass1234\",\"role\":\"user\"}"))
        .andExpect(status().isOk());

    mvc.perform(post("/api/v1/system/users")
            .cookie(adminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_mgr\",\"displayName\":\"测试库管\",\"password\":\"pass1234\",\"role\":\"manager\"}"))
        .andExpect(status().isOk());

    Cookie userCookie = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_user\",\"password\":\"pass1234\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("hdqn_session");

    mvc.perform(get("/api/v1/system/users").cookie(userCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/logs").cookie(userCookie))
        .andExpect(status().isForbidden());

    Cookie mgrCookie = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"rbac_mgr\",\"password\":\"pass1234\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("hdqn_session");

    mvc.perform(get("/api/v1/system/logs").cookie(mgrCookie))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/system/users").cookie(mgrCookie))
        .andExpect(status().isForbidden());

    mvc.perform(post("/api/v1/auth/logout").cookie(userCookie))
        .andExpect(status().isOk());
  }
}

package cn.edu.henu.hdqn;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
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

  @Autowired
  private ObjectMapper mapper;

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
  void multiSystemRbacScopedUsersDictsAndLogsWork() throws Exception {
    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
        .andExpect(status().isUnauthorized());

    MvcResult superLogin = mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"TestAdminPassword1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.superAdmin").value(true))
        .andExpect(jsonPath("$.data.accessibleSystems[0]").value("admin"))
        .andReturn();
    Cookie superCookie = superLogin.getResponse().getCookie("hdqn_session");

    // 平台总控台概览与目录
    mvc.perform(get("/api/v1/system/catalog").cookie(superCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(3));
    mvc.perform(get("/api/v1/system/overview").cookie(superCookie))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.superAdmins").value(1));

    // 总管创建：工作台账管理员、工作台账普通成员、设备管家管理员、设备库管
    mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(superCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"led_admin\",\"displayName\":\"台账管\",\"password\":\"pass1234\",\"systemRoles\":{\"ledger\":\"admin\"}}"))
        .andExpect(status().isOk());

    long ledMemberId = createAndReturnId(superCookie,
        "{\"username\":\"led_mem\",\"displayName\":\"台账成员\",\"password\":\"pass1234\",\"systemRoles\":{\"ledger\":\"member\"}}");

    mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(superCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"eq_admin\",\"displayName\":\"设备管\",\"password\":\"pass1234\",\"systemRoles\":{\"equipment\":\"admin\"}}"))
        .andExpect(status().isOk());

    mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(superCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"eq_mgr_rbac\",\"displayName\":\"设备库管\",\"password\":\"pass1234\",\"systemRoles\":{\"equipment\":\"manager\"}}"))
        .andExpect(status().isOk());

    Cookie ledAdminCookie = login("led_admin", "pass1234");
    Cookie ledMemCookie = login("led_mem", "pass1234");
    Cookie eqAdminCookie = login("eq_admin", "pass1234");
    Cookie eqMgrCookie = login("eq_mgr_rbac", "pass1234");

    // 跨子系统严格隔离：台账成员不可访问设备 API / 总控台；设备管理员不可访问台账 API / 总控台
    mvc.perform(get("/api/v1/equipment/devices").cookie(ledMemCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/overview").cookie(ledAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/ledger/articles").cookie(eqAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/users?scope=admin").cookie(ledAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/users?scope=equipment").cookie(ledAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/users?scope=equipment").cookie(eqMgrCookie))
        .andExpect(status().isForbidden());

    // 子系统管理员新建本系统账号
    long pureEqUserId = mapper.readTree(
        mvc.perform(post("/api/v1/system/users?scope=equipment")
                .cookie(eqAdminCookie)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"eq_pure\",\"displayName\":\"纯设备成员\",\"password\":\"pass1234\",\"role\":\"member\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.currentScopeRole").value("member"))
            .andReturn().getResponse().getContentAsString())
        .path("data").path("id").asLong();

    // 设备管理员将已有台账成员绑定到设备系统（共享账号）
    mvc.perform(post("/api/v1/system/users/bind?scope=equipment")
            .cookie(eqAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"led_mem\",\"role\":\"member\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.sharedAcrossSystems").value(true));

    // 跨系统共享账号防误删、防全局停用、防改密
    mvc.perform(delete("/api/v1/system/users/" + ledMemberId + "?scope=equipment").cookie(eqAdminCookie))
        .andExpect(status().isConflict());
    mvc.perform(post("/api/v1/system/users/" + ledMemberId + "/reset-password?scope=equipment")
            .cookie(eqAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"hack1234\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(put("/api/v1/system/users/" + ledMemberId + "?scope=equipment")
            .cookie(eqAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"篡改\",\"role\":\"member\",\"active\":false}"))
        .andExpect(status().isForbidden());

    // 仅允许调整本系统角色与移出本系统
    mvc.perform(put("/api/v1/system/users/" + ledMemberId + "?scope=equipment")
            .cookie(eqAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"台账成员\",\"role\":\"manager\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.currentScopeRole").value("manager"));
    mvc.perform(delete("/api/v1/system/users/" + ledMemberId + "/bind?scope=equipment").cookie(eqAdminCookie))
        .andExpect(status().isOk());

    // 纯本系统账号可被子管理员重置口令并删除
    mvc.perform(post("/api/v1/system/users/" + pureEqUserId + "/reset-password?scope=equipment")
            .cookie(eqAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"newpass123\"}"))
        .andExpect(status().isOk());
    mvc.perform(delete("/api/v1/system/users/" + pureEqUserId + "?scope=equipment").cookie(eqAdminCookie))
        .andExpect(status().isOk());

    // 分级字典边界：子管理员不可维护全局部门字典，不可跨系统维护对方字典
    mvc.perform(post("/api/v1/system/dicts/departments")
            .cookie(ledAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"非法部门\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/v1/system/dicts/categories")
            .cookie(ledAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"非法分类\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/v1/system/dicts/planCategories")
            .cookie(ledAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"原创专栏\"}"))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/system/dicts/planCategories").cookie(eqAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/v1/system/dicts/categories")
            .cookie(eqAdminCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"无人机\"}"))
        .andExpect(status().isOk());

    // 分级审计日志边界
    mvc.perform(get("/api/v1/system/logs?scope=admin").cookie(eqAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/logs?scope=ledger").cookie(eqAdminCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/logs?scope=ledger").cookie(ledMemCookie))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/system/logs?scope=ledger").cookie(ledAdminCookie))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/system/logs?scope=equipment").cookie(eqMgrCookie))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/system/logs?scope=admin").cookie(superCookie))
        .andExpect(status().isOk());

    mvc.perform(post("/api/v1/auth/logout").cookie(ledMemCookie))
        .andExpect(status().isOk());
  }

  private Cookie login(String username, String password) throws Exception {
    return mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("hdqn_session");
  }

  private long createAndReturnId(Cookie cookie, String json) throws Exception {
    String resp = mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    return mapper.readTree(resp).path("data").path("id").asLong();
  }
}

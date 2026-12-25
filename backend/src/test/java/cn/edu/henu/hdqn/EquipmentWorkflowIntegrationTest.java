package cn.edu.henu.hdqn;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class EquipmentWorkflowIntegrationTest {

  @Autowired
  private MockMvc mvc;

  @Autowired
  private ObjectMapper mapper;

  @Test
  void borrowApproveReturnDamagedAutoCreatesRepairAndRoleBoundariesWork() throws Exception {
    Cookie superCookie = login("admin", "TestAdminPassword1");
    createEquipmentUser(superCookie, "eq_admin_t", "设备管理员", "admin");
    createEquipmentUser(superCookie, "eq_mgr", "器材库管", "manager");
    createEquipmentUser(superCookie, "eq_user", "借用成员", "member");

    Cookie eqAdmin = login("eq_admin_t", "pass1234");
    Cookie mgr = login("eq_mgr", "pass1234");
    Cookie user = login("eq_user", "pass1234");

    // 普通成员不可录入设备
    mvc.perform(post("/api/v1/equipment/devices")
            .cookie(user)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"HDQN-DENY-001\",\"name\":\"越权设备\"}"))
        .andExpect(status().isForbidden());

    String devResp = mvc.perform(post("/api/v1/equipment/devices")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"HDQN-CAM-001\",\"name\":\"索尼 A7M4 相机\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("available"))
        .andReturn().getResponse().getContentAsString();
    long deviceId = mapper.readTree(devResp).path("data").path("id").asLong();

    String tomorrow = LocalDate.now().plusDays(1).toString();
    String borrowResp = mvc.perform(post("/api/v1/equipment/borrows")
            .cookie(user)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"deviceId\":" + deviceId + ",\"expectedReturnDate\":\"" + tomorrow + "\",\"purpose\":\"校园拍摄\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending"))
        .andReturn().getResponse().getContentAsString();
    long borrowId = mapper.readTree(borrowResp).path("data").path("id").asLong();

    // 普通成员不可审批借出
    mvc.perform(post("/api/v1/equipment/borrows/" + borrowId + "/approve")
            .cookie(user)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isForbidden());

    mvc.perform(post("/api/v1/equipment/borrows/" + borrowId + "/approve")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/devices/" + deviceId).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.device.status").value("borrowed"))
        .andExpect(jsonPath("$.data.borrows[0].applicantName").value("借用成员"));

    mvc.perform(post("/api/v1/equipment/devices/" + deviceId + "/retire").cookie(mgr))
        .andExpect(status().isConflict());

    mvc.perform(post("/api/v1/equipment/borrows/" + borrowId + "/return")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"conditionIn\":\"bad\",\"returnNote\":\"镜头对焦失灵\"}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/devices/" + deviceId).cookie(mgr))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.device.status").value("repair"));

    String repairsResp = mvc.perform(get("/api/v1/equipment/repairs").cookie(mgr))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    JsonNode repairItems = mapper.readTree(repairsResp).path("data").path("items");
    long repairId = repairItems.get(0).path("id").asLong();

    // 库管不可删除报修工单，但可完结
    mvc.perform(delete("/api/v1/equipment/repairs/" + repairId).cookie(mgr))
        .andExpect(status().isForbidden());

    mvc.perform(post("/api/v1/equipment/repairs/" + repairId + "/resolve")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"result\":\"售后校准完毕\"}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/devices/" + deviceId).cookie(mgr))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.device.status").value("available"));

    // 设备管理员可删除报修工单
    mvc.perform(delete("/api/v1/equipment/repairs/" + repairId).cookie(eqAdmin))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/dashboard").cookie(mgr))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totals.devices").value(1));
  }

  private Cookie login(String username, String password) throws Exception {
    return mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getCookie("hdqn_session");
  }

  private void createEquipmentUser(Cookie superCookie, String username, String name, String role) throws Exception {
    mvc.perform(post("/api/v1/system/users?scope=admin")
            .cookie(superCookie)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"" + username + "\",\"displayName\":\"" + name
                + "\",\"password\":\"pass1234\",\"systemRoles\":{\"equipment\":\"" + role + "\"}}"))
        .andExpect(status().isOk());
  }
}

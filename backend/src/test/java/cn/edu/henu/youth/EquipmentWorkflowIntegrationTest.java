package cn.edu.henu.youth;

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
  void borrowApproveReturnDamagedAutoCreatesRepairAndResolveRestoresDevice() throws Exception {
    Cookie adminCookie = login("admin", "TestAdminPassword1");
    createUser(adminCookie, "eq_mgr", "器材管理员", "manager");
    createUser(adminCookie, "eq_user", "借用成员", "user");

    Cookie mgr = login("eq_mgr", "pass1234");
    Cookie user = login("eq_user", "pass1234");

    // 库管创建设备
    String devResp = mvc.perform(post("/api/v1/equipment/devices")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"QM-CAM-001\",\"name\":\"索尼 A7M4 相机\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("available"))
        .andReturn().getResponse().getContentAsString();
    long deviceId = mapper.readTree(devResp).path("data").path("id").asLong();

    // 普通用户提交借出申请（pending）
    String tomorrow = LocalDate.now().plusDays(1).toString();
    String borrowResp = mvc.perform(post("/api/v1/equipment/borrows")
            .cookie(user)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"device_id\":" + deviceId + ",\"expected_return_date\":\"" + tomorrow + "\",\"purpose\":\"校园拍摄\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("pending"))
        .andReturn().getResponse().getContentAsString();
    long borrowId = mapper.readTree(borrowResp).path("data").path("id").asLong();

    // 库管审批通过 -> 设备变为 borrowed
    mvc.perform(post("/api/v1/equipment/borrows/" + borrowId + "/approve")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/devices/" + deviceId).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("borrowed"));

    // 借出中设备禁止报废
    mvc.perform(post("/api/v1/equipment/devices/" + deviceId + "/retire").cookie(mgr))
        .andExpect(status().isConflict());

    // 归还验收选择严重损坏（bad） -> 自动转 repair 并生成维修工单
    mvc.perform(post("/api/v1/equipment/borrows/" + borrowId + "/return")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"condition_in\":\"bad\",\"return_note\":\"镜头对焦失灵\"}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/devices/" + deviceId).cookie(mgr))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("repair"));

    String repairsResp = mvc.perform(get("/api/v1/equipment/repairs").cookie(mgr))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    JsonNode repairItems = mapper.readTree(repairsResp).path("data").path("items");
    long repairId = repairItems.get(0).path("id").asLong();

    // 完成维修 -> 设备恢复 available
    mvc.perform(post("/api/v1/equipment/repairs/" + repairId + "/resolve")
            .cookie(mgr)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"result\":\"售后校准完毕\"}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/equipment/devices/" + deviceId).cookie(mgr))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("available"));

    // 设备概览仪表盘接口正常
    mvc.perform(get("/api/v1/equipment/dashboard").cookie(mgr))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totals.devices").value(1));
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

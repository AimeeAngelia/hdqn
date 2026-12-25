package cn.edu.henu.youth.equipment.repair;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.equipment.device.DeviceRepository;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepairService {

  public record RepairCreateInput(Long deviceId, String description) {
  }

  public record RepairResolveInput(String result) {
  }

  private final RepairRepository repairs;
  private final DeviceRepository devices;
  private final AuditService audit;
  private final ClockService clock;

  public RepairService(RepairRepository repairs, DeviceRepository devices, AuditService audit, ClockService clock) {
    this.repairs = repairs;
    this.devices = devices;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> list(AuthUser user, String status, String keyword, boolean mine, int page, int pageSize) {
    Long reporterId = (mine || !user.canManageEquipment()) ? user.id() : null;
    return repairs.page(status, keyword, reporterId, Math.max(1, page), Math.min(100, Math.max(1, pageSize)));
  }

  @Transactional
  public Map<String, Object> create(RepairCreateInput input, AuthUser user, String ip) {
    if (input == null || input.deviceId() == null) {
      throw ApiException.badRequest("请选择设备");
    }
    String description = Texts.clean(input.description(), 500);
    if (description == null) {
      throw ApiException.badRequest("请填写故障描述");
    }
    Map<String, Object> device = devices.findById(input.deviceId());
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    String status = String.valueOf(device.get("status"));
    if ("retired".equals(status)) {
      throw ApiException.conflict("已报废设备不可报修");
    }
    long id = repairs.insert(input.deviceId(), user.id(), description, clock.now());
    if ("available".equals(status)) {
      devices.setStatus(input.deviceId(), "repair", clock.now());
    }
    audit.log("equipment", user, "repair.create", "device", input.deviceId(),
        "提交报修「" + device.get("code") + " " + device.get("name") + "」：" + description, null, ip);
    return Map.of("id", id);
  }

  @Transactional
  public void resolve(long id, RepairResolveInput input, AuthUser user, String ip) {
    Map<String, Object> record = repairs.findRaw(id);
    if (record == null) {
      throw ApiException.notFound("维修工单不存在");
    }
    if ("done".equals(String.valueOf(record.get("status")))) {
      throw ApiException.conflict("该工单已完成");
    }
    String result = input == null ? null : Texts.clean(input.result(), 500);
    repairs.resolve(id, result, clock.now());

    long deviceId = ((Number) record.get("device_id")).longValue();
    Map<String, Object> device = devices.findById(deviceId);
    if (device != null && "repair".equals(String.valueOf(device.get("status")))) {
      devices.setStatus(deviceId, "available", clock.now());
    }
    audit.log("equipment", user, "repair.resolve", "device", deviceId,
        "完成维修工单 #" + id + "（处理结果：" + (result == null ? "无" : result) + "）", null, ip);
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    Map<String, Object> record = repairs.findRaw(id);
    if (record == null) {
      throw ApiException.notFound("维修工单不存在");
    }
    repairs.delete(id);
    long deviceId = ((Number) record.get("device_id")).longValue();
    audit.log("equipment", user, "repair.delete", "device", deviceId, "删除维修工单 #" + id, null, ip);
  }
}

package cn.edu.henu.youth.equipment.borrow;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.equipment.device.DeviceRepository;
import cn.edu.henu.youth.equipment.repair.RepairRepository;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BorrowService {

  public record BorrowCreateInput(Long deviceId, String expectedReturnDate, String purpose, String note) {
  }

  public record ApproveInput(String expectedReturnDate) {
  }

  public record RejectInput(String reason) {
  }

  public record ReturnInput(String conditionIn, String returnNote) {
  }

  private final BorrowRepository borrows;
  private final DeviceRepository devices;
  private final RepairRepository repairs;
  private final AuditService audit;
  private final ClockService clock;

  public BorrowService(BorrowRepository borrows, DeviceRepository devices, RepairRepository repairs,
      AuditService audit, ClockService clock) {
    this.borrows = borrows;
    this.devices = devices;
    this.repairs = repairs;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> list(AuthUser user, String keyword, String status, boolean overdueOnly,
      int page, int pageSize) {
    Long applicantId = user.canManageEquipment() ? null : user.id();
    return borrows.page(keyword, status, overdueOnly, applicantId,
        Math.max(1, page), Math.min(100, Math.max(1, pageSize)));
  }

  public Map<String, Object> mine(AuthUser user, String keyword, String status, int page, int pageSize) {
    return borrows.page(keyword, status, false, user.id(),
        Math.max(1, page), Math.min(100, Math.max(1, pageSize)));
  }

  public Map<String, Object> overdue(AuthUser user, String keyword, int page, int pageSize) {
    Long applicantId = user.canManageEquipment() ? null : user.id();
    return borrows.page(keyword, null, true, applicantId,
        Math.max(1, page), Math.min(100, Math.max(1, pageSize)));
  }

  @Transactional
  public Map<String, Object> create(BorrowCreateInput input, AuthUser user, String ip) {
    if (input == null || input.deviceId() == null) {
      throw ApiException.badRequest("请选择设备");
    }
    LocalDate expected = Texts.parseDate(input.expectedReturnDate());
    if (expected == null) {
      throw ApiException.badRequest("请选择预计归还日期");
    }
    LocalDate today = clock.today();
    if (expected.isBefore(today)) {
      throw ApiException.badRequest("预计归还日期不能早于今天");
    }

    Map<String, Object> device = devices.findById(input.deviceId());
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    if (!"available".equals(String.valueOf(device.get("status")))) {
      throw ApiException.conflict("该设备当前不可借出");
    }

    boolean autoApproved = user.canManageEquipment();
    String status = autoApproved ? "approved" : "pending";
    long id = borrows.insert(input.deviceId(), user.id(), user.effectiveName(), user.departmentId(),
        Texts.clean(input.purpose(), 255), autoApproved ? today : null, expected, status,
        autoApproved ? user.id() : null, Texts.clean(input.note(), 500), clock.now());

    if (autoApproved) {
      devices.setStatus(input.deviceId(), "borrowed", clock.now());
    }
    audit.log("equipment", user, autoApproved ? "borrow.direct" : "borrow.apply", "device", input.deviceId(),
        "设备「" + device.get("code") + " " + device.get("name") + "」"
            + (autoApproved ? "直接登记借出" : "提交借出申请"),
        AuditService.snapshot("borrow_id", id, "expected_return_date", expected.toString()), ip);

    Map<String, Object> data = new LinkedHashMap<>();
    data.put("id", id);
    data.put("status", status);
    data.put("auto_approved", autoApproved);
    return data;
  }

  @Transactional
  public void approve(long id, ApproveInput input, AuthUser user, String ip) {
    Map<String, Object> record = requireRecord(id);
    if (!"pending".equals(String.valueOf(record.get("status")))) {
      throw ApiException.conflict("该申请已处理");
    }
    long deviceId = ((Number) record.get("device_id")).longValue();
    if (!"available".equals(devices.statusOf(deviceId))) {
      throw ApiException.conflict("设备当前不可借出，可能已被他人借出");
    }
    LocalDate today = clock.today();
    LocalDate expected = input != null && input.expectedReturnDate() != null && !input.expectedReturnDate().isBlank()
        ? Texts.parseDate(input.expectedReturnDate())
        : (LocalDate) record.get("expected_return_date");
    if (expected == null || expected.isBefore(today)) {
      throw ApiException.badRequest("预计归还日期无效");
    }
    borrows.approve(id, today, expected, user.id());
    devices.setStatus(deviceId, "borrowed", clock.now());
    audit.log("equipment", user, "borrow.approve", "device", deviceId,
        "审批通过借出申请 #" + id + "（借用人：" + record.get("borrower_name") + "）", null, ip);
  }

  @Transactional
  public void reject(long id, RejectInput input, AuthUser user, String ip) {
    Map<String, Object> record = requireRecord(id);
    if (!"pending".equals(String.valueOf(record.get("status")))) {
      throw ApiException.conflict("该申请已处理");
    }
    String reason = input == null ? null : Texts.clean(input.reason(), 255);
    borrows.reject(id, reason);
    long deviceId = ((Number) record.get("device_id")).longValue();
    audit.log("equipment", user, "borrow.reject", "device", deviceId,
        "驳回借出申请 #" + id + "，原因：" + (reason == null ? "无" : reason), null, ip);
  }

  @Transactional
  public Map<String, Object> returnDevice(long id, ReturnInput input, AuthUser user, String ip) {
    Map<String, Object> record = requireRecord(id);
    long applicantId = ((Number) record.get("applicant_id")).longValue();
    if (!user.canManageEquipment() && applicantId != user.id()) {
      throw ApiException.forbidden("只能归还自己借用的设备");
    }
    if (!"approved".equals(String.valueOf(record.get("status"))) || record.get("actual_return_date") != null) {
      throw ApiException.conflict("该记录不可归还");
    }
    String conditionIn = input == null ? null : Texts.clean(input.conditionIn(), 20);
    if (conditionIn == null || (!"good".equals(conditionIn) && !"minor".equals(conditionIn) && !"bad".equals(conditionIn))) {
      throw ApiException.badRequest("请选择归还验收结果（good / minor / bad）");
    }

    long deviceId = ((Number) record.get("device_id")).longValue();
    borrows.markReturned(id, clock.today(), conditionIn, input == null ? null : Texts.clean(input.returnNote(), 500));
    Map<String, Object> device = devices.findById(deviceId);
    String label = device == null ? "#" + deviceId : device.get("code") + " " + device.get("name");

    if ("bad".equals(conditionIn)) {
      devices.setStatus(deviceId, "repair", clock.now());
      long repairId = repairs.insert(deviceId, user.id(),
          "归还验收发现严重损坏（借用人：" + record.get("borrower_name") + "）", clock.now());
      audit.log("equipment", user, "borrow.return_damaged", "device", deviceId,
          "设备「" + label + "」归还验收为严重损坏，已自动转维修并生成工单 #" + repairId, null, ip);
    } else {
      devices.setStatus(deviceId, "available", clock.now());
      String condLabel = "good".equals(conditionIn) ? "完好" : "轻微损坏";
      audit.log("equipment", user, "borrow.return", "device", deviceId,
          "设备「" + label + "」登记归还，验收：" + condLabel, null, ip);
    }
    return Map.of("condition_in", conditionIn);
  }

  @Transactional
  public void cancel(long id, AuthUser user, String ip) {
    Map<String, Object> record = requireRecord(id);
    long applicantId = ((Number) record.get("applicant_id")).longValue();
    if (applicantId != user.id() && !user.canManageEquipment()) {
      throw ApiException.forbidden("无权撤回他人申请");
    }
    if (!"pending".equals(String.valueOf(record.get("status")))) {
      throw ApiException.conflict("仅待审批的申请可撤回");
    }
    borrows.cancel(id);
    long deviceId = ((Number) record.get("device_id")).longValue();
    audit.log("equipment", user, "borrow.cancel", "device", deviceId, "撤回借出申请 #" + id, null, ip);
  }

  private Map<String, Object> requireRecord(long id) {
    Map<String, Object> record = borrows.findRaw(id);
    if (record == null) {
      throw ApiException.notFound("借还记录不存在");
    }
    return record;
  }
}

package cn.edu.henu.youth.equipment.device;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.SqlErrors;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.equipment.borrow.BorrowRepository;
import cn.edu.henu.youth.equipment.repair.RepairRepository;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
import cn.edu.henu.youth.system.dict.DictService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeviceService {

  public record DeviceInput(
      String code,
      String name,
      String model,
      String spec,
      Long categoryId,
      Long locationId,
      String owner,
      String purchaseDate,
      BigDecimal price,
      String supplier,
      String note) {
  }

  public record ImportItem(
      String code,
      String name,
      String model,
      String spec,
      String category,
      String location,
      String owner,
      String purchaseDate,
      BigDecimal price,
      String supplier,
      String note) {
  }

  private final DeviceRepository devices;
  private final BorrowRepository borrows;
  private final RepairRepository repairs;
  private final DictService dicts;
  private final AuditService audit;
  private final ClockService clock;

  public DeviceService(DeviceRepository devices, BorrowRepository borrows, RepairRepository repairs,
      DictService dicts, AuditService audit, ClockService clock) {
    this.devices = devices;
    this.borrows = borrows;
    this.repairs = repairs;
    this.dicts = dicts;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> list(String keyword, Long categoryId, Long locationId, String status,
      int page, int pageSize) {
    return devices.page(keyword, categoryId, locationId, status,
        Math.max(1, page), Math.min(1000, Math.max(1, pageSize)));
  }

  public List<Map<String, Object>> options(String excludeStatus, boolean onlyAvailable) {
    return devices.options(excludeStatus, onlyAvailable);
  }

  public Map<String, Long> statusCounts() {
    return devices.statusCounts();
  }

  public Map<String, Object> detail(long id) {
    Map<String, Object> device = devices.findById(id);
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    Map<String, Object> data = new LinkedHashMap<>(device);
    data.put("borrows", borrows.listByDevice(id));
    data.put("repairs", repairs.listByDevice(id));
    data.put("logs", audit.listByEntity("device", id, 50));
    return data;
  }

  @Transactional
  public Map<String, Object> create(DeviceInput input, AuthUser user, String ip) {
    String code = Texts.clean(input.code(), 64);
    String name = Texts.clean(input.name(), 160);
    if (code == null || name == null) {
      throw ApiException.badRequest("设备编号和名称必填");
    }
    if (devices.codeExists(code)) {
      throw ApiException.conflict("设备编号「" + code + "」已存在");
    }
    long id = devices.insert(code, name, Texts.clean(input.model(), 120), Texts.clean(input.spec(), 255),
        input.categoryId(), input.locationId(), Texts.clean(input.owner(), 64),
        Texts.parseDate(input.purchaseDate()), input.price(), Texts.clean(input.supplier(), 120),
        Texts.clean(input.note(), 500), clock.now());
    audit.log("equipment", user, "device.create", "device", id,
        "新增设备「" + code + " " + name + "」", null, ip);
    return devices.findById(id);
  }

  @Transactional
  public Map<String, Object> update(long id, DeviceInput input, AuthUser user, String ip) {
    Map<String, Object> existing = devices.findById(id);
    if (existing == null) {
      throw ApiException.notFound("设备不存在");
    }
    String name = Texts.clean(input.name(), 160);
    if (name == null) {
      throw ApiException.badRequest("设备名称必填");
    }
    devices.update(id, name, Texts.clean(input.model(), 120), Texts.clean(input.spec(), 255),
        input.categoryId(), input.locationId(), Texts.clean(input.owner(), 64),
        Texts.parseDate(input.purchaseDate()), input.price(), Texts.clean(input.supplier(), 120),
        Texts.clean(input.note(), 500), clock.now());
    audit.log("equipment", user, "device.update", "device", id,
        "编辑设备「" + existing.get("code") + " " + name + "」", null, ip);
    return devices.findById(id);
  }

  @Transactional
  public void retire(long id, AuthUser user, String ip) {
    Map<String, Object> device = devices.findById(id);
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    String status = String.valueOf(device.get("status"));
    if ("borrowed".equals(status)) {
      throw ApiException.conflict("设备正在借出中，无法报废");
    }
    if ("retired".equals(status)) {
      throw ApiException.conflict("设备已是报废状态");
    }
    devices.setStatus(id, "retired", clock.now());
    audit.log("equipment", user, "device.retire", "device", id,
        "设备「" + device.get("code") + " " + device.get("name") + "」已报废", null, ip);
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    Map<String, Object> device = devices.findById(id);
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    String status = String.valueOf(device.get("status"));
    if ("borrowed".equals(status) || "repair".equals(status)) {
      throw ApiException.conflict("设备正在借出或维修中，无法删除");
    }
    try {
      devices.delete(id);
    } catch (DataAccessException error) {
      if (SqlErrors.isForeignKeyViolation(error)) {
        throw ApiException.conflict("该设备存在借还或维修记录，无法删除，建议改为报废");
      }
      throw error;
    }
    audit.log("equipment", user, "device.delete", "device", id,
        "删除设备「" + device.get("code") + " " + device.get("name") + "」", null, ip);
  }

  @Transactional
  public Map<String, Object> importItems(List<ImportItem> items, AuthUser user, String ip) {
    if (items == null || items.isEmpty()) {
      throw ApiException.badRequest("导入数据为空");
    }
    int inserted = 0;
    int skipped = 0;
    for (ImportItem item : items) {
      String code = Texts.clean(item.code(), 64);
      String name = Texts.clean(item.name(), 160);
      if (code == null || name == null || devices.codeExists(code)) {
        skipped += 1;
        continue;
      }
      Long categoryId = dicts.getOrCreateId("categories", item.category());
      Long locationId = dicts.getOrCreateId("locations", item.location());
      devices.insert(code, name, Texts.clean(item.model(), 120), Texts.clean(item.spec(), 255),
          categoryId, locationId, Texts.clean(item.owner(), 64), Texts.parseDate(item.purchaseDate()),
          item.price(), Texts.clean(item.supplier(), 120), Texts.clean(item.note(), 500), clock.now());
      inserted += 1;
    }
    audit.log("equipment", user, "device.import", "device", null,
        "批量导入设备：新增 " + inserted + " 台，跳过 " + skipped + " 台",
        Map.of("inserted", inserted, "skipped", skipped), ip);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("inserted", inserted);
    result.put("skipped", skipped);
    return result;
  }
}

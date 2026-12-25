package cn.edu.henu.hdqn.equipment.device;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.PageResponse;
import cn.edu.henu.hdqn.common.SqlErrors;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.equipment.borrow.BorrowRepository;
import cn.edu.henu.hdqn.equipment.repair.RepairRepository;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.dict.DictService;
import java.math.BigDecimal;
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

  public PageResponse<DeviceDtos.DeviceView> list(String keyword, Long categoryId, Long locationId, String status,
      int page, int pageSize) {
    return devices.page(keyword, categoryId, locationId, status,
        Math.max(1, page), Math.min(1000, Math.max(1, pageSize)));
  }

  public List<DeviceDtos.DeviceOptionView> options(String excludeStatus, boolean onlyAvailable) {
    return devices.options(excludeStatus, onlyAvailable);
  }

  public DeviceDtos.DeviceStatusCounts statusCounts() {
    return devices.statusCounts();
  }

  public DeviceDtos.DeviceDetailView detail(long id) {
    DeviceDtos.DeviceView device = devices.findById(id);
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    return new DeviceDtos.DeviceDetailView(
        device,
        borrows.listByDevice(id),
        repairs.listByDevice(id),
        audit.listByEntity("device", id, 50));
  }

  @Transactional
  public DeviceDtos.DeviceView create(DeviceInput input, AuthUser user, String ip) {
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
    audit.log("equipment", "equipment", user, "device.create", "device", id,
        "新增设备「" + code + " " + name + "」", null, ip);
    return devices.findById(id);
  }

  @Transactional
  public DeviceDtos.DeviceView update(long id, DeviceInput input, AuthUser user, String ip) {
    DeviceDtos.DeviceView existing = devices.findById(id);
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
    audit.log("equipment", "equipment", user, "device.update", "device", id,
        "编辑设备「" + existing.code() + " " + name + "」", null, ip);
    return devices.findById(id);
  }

  @Transactional
  public void retire(long id, AuthUser user, String ip) {
    DeviceDtos.DeviceView device = devices.findById(id);
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    if ("borrowed".equals(device.status())) {
      throw ApiException.conflict("设备正在借出中，无法报废");
    }
    if ("retired".equals(device.status())) {
      throw ApiException.conflict("设备已是报废状态");
    }
    devices.setStatus(id, "retired", clock.now());
    audit.log("equipment", "equipment", user, "device.retire", "device", id,
        "设备「" + device.code() + " " + device.name() + "」已报废", null, ip);
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    DeviceDtos.DeviceView device = devices.findById(id);
    if (device == null) {
      throw ApiException.notFound("设备不存在");
    }
    if ("borrowed".equals(device.status()) || "repair".equals(device.status())) {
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
    audit.log("equipment", "equipment", user, "device.delete", "device", id,
        "删除设备「" + device.code() + " " + device.name() + "」", null, ip);
  }

  @Transactional
  public DeviceDtos.ImportResult importItems(List<ImportItem> items, AuthUser user, String ip) {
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
    audit.log("equipment", "equipment", user, "device.import", "device", null,
        "批量导入设备：新增 " + inserted + " 台，跳过 " + skipped + " 台",
        Map.of("inserted", inserted, "skipped", skipped), ip);
    return new DeviceDtos.ImportResult(inserted, skipped);
  }
}

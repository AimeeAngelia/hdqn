package cn.edu.henu.hdqn.system.dict;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.SqlErrors;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DictService {

  private final DictRepository dicts;
  private final AuditService audit;
  private final ClockService clock;

  public DictService(DictRepository dicts, AuditService audit, ClockService clock) {
    this.dicts = dicts;
    this.audit = audit;
    this.clock = clock;
  }

  public List<DictRepository.DictItem> list(String type, AuthUser user) {
    DictRepository.DictSpec spec = dicts.resolveSpec(type);
    if (!DictRepository.SCOPE_GLOBAL.equals(spec.ownerScope()) && !user.hasSystemAccess(spec.ownerScope())) {
      throw ApiException.forbidden("当前账号无权查看「" + spec.label() + "」字典");
    }
    return dicts.list(type);
  }

  public List<DictRepository.DictItem> listInternal(String type) {
    return dicts.list(type);
  }

  public Long getOrCreateId(String type, String name) {
    String cleaned = Texts.clean(name, 64);
    if (cleaned == null) {
      return null;
    }
    Long existing = dicts.findIdByName(type, cleaned);
    if (existing != null) {
      return existing;
    }
    return dicts.insert(type, cleaned, clock.now());
  }

  @Transactional
  public DictRepository.DictItem create(String type, String rawName, AuthUser user, String ip) {
    DictRepository.DictSpec spec = requireWritePermission(type, user);
    String name = Texts.clean(rawName, 64);
    if (name == null) {
      throw ApiException.badRequest("名称必填");
    }
    String auditSystem = auditSystemOf(spec);
    try {
      long id = dicts.insert(type, name, clock.now());
      DictRepository.DictItem created = dicts.findById(type, id);
      audit.log(auditSystem, "system", user, "dict.create", type, id,
          "新增" + spec.label() + "「" + name + "」", null, ip);
      return created;
    } catch (DataAccessException error) {
      if (SqlErrors.isUniqueViolation(error)) {
        throw ApiException.conflict(spec.label() + "「" + name + "」已存在");
      }
      throw error;
    }
  }

  @Transactional
  public DictRepository.DictItem rename(String type, long id, String rawName, AuthUser user, String ip) {
    DictRepository.DictSpec spec = requireWritePermission(type, user);
    String name = Texts.clean(rawName, 64);
    if (name == null) {
      throw ApiException.badRequest("名称必填");
    }
    DictRepository.DictItem existing = dicts.findById(type, id);
    if (existing == null) {
      throw ApiException.notFound(spec.label() + "不存在");
    }
    String auditSystem = auditSystemOf(spec);
    try {
      dicts.rename(type, id, name);
      DictRepository.DictItem updated = dicts.findById(type, id);
      audit.log(auditSystem, "system", user, "dict.update", type, id,
          "重命名" + spec.label() + "：「" + existing.name() + "」→「" + name + "」", null, ip);
      return updated;
    } catch (DataAccessException error) {
      if (SqlErrors.isUniqueViolation(error)) {
        throw ApiException.conflict(spec.label() + "「" + name + "」已存在");
      }
      throw error;
    }
  }

  @Transactional
  public void delete(String type, long id, AuthUser user, String ip) {
    DictRepository.DictSpec spec = requireWritePermission(type, user);
    DictRepository.DictItem existing = dicts.findById(type, id);
    if (existing == null) {
      throw ApiException.notFound(spec.label() + "不存在");
    }
    String auditSystem = auditSystemOf(spec);
    try {
      dicts.delete(type, id);
      audit.log(auditSystem, "system", user, "dict.delete", type, id,
          "删除" + spec.label() + "「" + existing.name() + "」", null, ip);
    } catch (DataAccessException error) {
      if (SqlErrors.isForeignKeyViolation(error)) {
        throw ApiException.conflict("「" + existing.name() + "」已被业务数据引用，无法删除");
      }
      throw error;
    }
  }

  private DictRepository.DictSpec requireWritePermission(String type, AuthUser user) {
    DictRepository.DictSpec spec = dicts.resolveSpec(type);
    if (DictRepository.SCOPE_GLOBAL.equals(spec.ownerScope())) {
      if (!user.superAdmin()) {
        throw ApiException.forbidden("全局公共字典「" + spec.label() + "」仅总系统管理员可维护");
      }
      return spec;
    }
    if (!user.isSystemAdmin(spec.ownerScope())) {
      throw ApiException.forbidden("「" + spec.label() + "」仅"
          + SystemRegistry.systemLabel(spec.ownerScope()) + "管理员或总系统管理员可维护");
    }
    return spec;
  }

  private String auditSystemOf(DictRepository.DictSpec spec) {
    return DictRepository.SCOPE_GLOBAL.equals(spec.ownerScope()) ? SystemRegistry.ADMIN : spec.ownerScope();
  }
}

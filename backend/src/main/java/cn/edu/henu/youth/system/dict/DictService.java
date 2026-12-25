package cn.edu.henu.youth.system.dict;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.SqlErrors;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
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

  public List<DictRepository.DictItem> list(String type) {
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
    dicts.resolveTable(type);
    String name = Texts.clean(rawName, 64);
    if (name == null) {
      throw ApiException.badRequest("名称必填");
    }
    String label = dicts.labelOf(type);
    try {
      long id = dicts.insert(type, name, clock.now());
      DictRepository.DictItem created = dicts.findById(type, id);
      audit.log("system", user, "dict.create", type, id, "新增" + label + "「" + name + "」", null, ip);
      return created;
    } catch (DataAccessException error) {
      if (SqlErrors.isUniqueViolation(error)) {
        throw ApiException.conflict(label + "「" + name + "」已存在");
      }
      throw error;
    }
  }

  @Transactional
  public DictRepository.DictItem rename(String type, long id, String rawName, AuthUser user, String ip) {
    dicts.resolveTable(type);
    String name = Texts.clean(rawName, 64);
    if (name == null) {
      throw ApiException.badRequest("名称必填");
    }
    String label = dicts.labelOf(type);
    DictRepository.DictItem existing = dicts.findById(type, id);
    if (existing == null) {
      throw ApiException.notFound(label + "不存在");
    }
    try {
      dicts.rename(type, id, name);
      DictRepository.DictItem updated = dicts.findById(type, id);
      audit.log("system", user, "dict.update", type, id,
          "重命名" + label + "：「" + existing.name() + "」→「" + name + "」", null, ip);
      return updated;
    } catch (DataAccessException error) {
      if (SqlErrors.isUniqueViolation(error)) {
        throw ApiException.conflict(label + "「" + name + "」已存在");
      }
      throw error;
    }
  }

  @Transactional
  public void delete(String type, long id, AuthUser user, String ip) {
    dicts.resolveTable(type);
    String label = dicts.labelOf(type);
    DictRepository.DictItem existing = dicts.findById(type, id);
    if (existing == null) {
      throw ApiException.notFound(label + "不存在");
    }
    try {
      dicts.delete(type, id);
      audit.log("system", user, "dict.delete", type, id, "删除" + label + "「" + existing.name() + "」", null, ip);
    } catch (DataAccessException error) {
      if (SqlErrors.isForeignKeyViolation(error)) {
        throw ApiException.conflict("「" + existing.name() + "」已被业务数据引用，无法删除");
      }
      throw error;
    }
  }
}

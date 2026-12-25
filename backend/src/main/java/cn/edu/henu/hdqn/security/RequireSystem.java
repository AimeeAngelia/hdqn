package cn.edu.henu.hdqn.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明接口或控制器所属的子系统及允许的角色集合。
 * - value="admin" 时仅允许总系统管理员（isSuperAdmin）访问
 * - 其他业务子系统：需拥有该系统准入权限（总系统管理员或 user_system_roles 绑定）
 * - roles 非空时，非总管账号在该子系统的角色必须命中 roles
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireSystem {
  String value();
  String[] roles() default {};
}

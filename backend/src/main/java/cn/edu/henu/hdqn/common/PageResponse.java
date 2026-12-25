package cn.edu.henu.hdqn.common;

import java.util.List;

/**
 * 统一分页响应结构（camelCase）。
 */
public record PageResponse<T>(List<T> items, long total, int page, int pageSize) {
}

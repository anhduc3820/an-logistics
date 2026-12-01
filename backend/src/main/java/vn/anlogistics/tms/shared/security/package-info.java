/**
 * Phân quyền dùng chung (ADR-18, ADR-23): mã quyền, bốn đánh dấu use case và {@code PermissionChecker}. Mọi phân hệ
 * dùng được mà không phụ thuộc {@code identity}.
 */
@NamedInterface("security")
@NullMarked
package vn.anlogistics.tms.shared.security;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.NamedInterface;

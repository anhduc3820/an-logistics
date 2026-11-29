package vn.anlogistics.tms.shared;

import java.util.UUID;

/**
 * Phạm vi dòng dữ liệu người gọi được thấy, áp vào SQL (không phải Casbin): công ty; điều kiện chi nhánh, chuyến của
 * chính tài xế (BR-19, Đ-27), phần đối soát của nhật ký (Đ-29) thêm ở P02/P04 (tab 7 § Quyền).
 */
public record AccessScope(UUID companyId) {}

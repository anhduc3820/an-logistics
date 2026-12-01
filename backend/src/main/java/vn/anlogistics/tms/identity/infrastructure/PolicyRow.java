package vn.anlogistics.tms.identity.infrastructure;

import java.util.List;

/** Một dòng {@code identity.casbin_rule}: {@code ptype} và các giá trị {@code v0…} khác null (Đ-23). */
record PolicyRow(String ptype, List<String> values) {}

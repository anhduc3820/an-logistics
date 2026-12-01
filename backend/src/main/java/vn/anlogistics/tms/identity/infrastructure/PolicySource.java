package vn.anlogistics.tms.identity.infrastructure;

import java.util.List;

/** Nơi lưu chính sách: phiên bản hiện hành và toàn bộ dòng. */
interface PolicySource {

    long currentVersion();

    List<PolicyRow> fetch();
}

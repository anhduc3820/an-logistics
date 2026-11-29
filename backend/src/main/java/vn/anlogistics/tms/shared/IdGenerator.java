package vn.anlogistics.tms.shared;

import java.util.UUID;

/** Sinh khoá chính UUIDv7 ở ứng dụng (ADR-14); domain dùng interface này để kiểm thử được bằng bộ sinh cố định. */
public interface IdGenerator {

    UUID newId();
}

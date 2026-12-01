package vn.anlogistics.tms.shared;

import java.util.List;

/** Một trang của danh sách trên web: {@code {items, page, size, total}} (tab 4 § Quy ước API, dòng Phân trang). */
public record PageResult<T>(List<T> items, int page, int size, long total) {

    public PageResult {
        items = List.copyOf(items);
    }
}

package vn.anlogistics.tms.settlement.domain;

/** Cờ trên dòng bảng kê ({@code settlement.statement_lines.flags}; tab 3, BR-18, BR-22, BR-23). */
public final class LineFlags {

    public static final String EDITED = "edited";
    public static final String BACKFILLED = "backfilled";
    public static final String LATE_ENTRY = "late_entry";

    private LineFlags() {}
}

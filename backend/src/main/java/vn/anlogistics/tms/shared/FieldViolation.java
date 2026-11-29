package vn.anlogistics.tms.shared;

/** Một phần tử của {@code errors[]} trong Problem Details: {@code {field, code, message}} (tab 4 § Quy ước API). */
public record FieldViolation(String field, String code, String message) {}

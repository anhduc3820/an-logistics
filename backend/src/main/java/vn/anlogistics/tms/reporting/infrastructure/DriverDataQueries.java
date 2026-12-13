package vn.anlogistics.tms.reporting.infrastructure;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Dựng file ZIP dữ liệu của một tài xế (hồ sơ, giấy tờ, chuyến, vị trí, đồng ý) từ các view
 * {@code reporting.v_driver_data_*}, mỗi view một file CSV UTF-8 (tab 7 § Dữ liệu cá nhân).
 */
@Component
public class DriverDataQueries {

    private static final String[][] FILES = {
        {"ho-so.csv", "v_driver_data_profile", "driver_id"},
        {"giay-to.csv", "v_driver_data_documents", "doc_type, doc_no"},
        {"chuyen.csv", "v_driver_data_trips", "started_at nulls last, trip_id"},
        {"vi-tri.csv", "v_driver_data_locations", "recorded_at"},
        {"dong-y.csv", "v_driver_data_consents", "granted_at"},
    };

    private final JdbcClient jdbc;

    DriverDataQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(UUID companyId, UUID driverId) {
        return jdbc.sql("select count(*) from reporting.v_driver_data_profile where company_id = :c and driver_id = :d")
                        .param("c", companyId)
                        .param("d", driverId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    public byte[] zip(UUID companyId, UUID driverId) {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (String[] file : FILES) {
                zip.putNextEntry(new ZipEntry(file[0]));
                var csv = new StringBuilder("﻿");
                jdbc.sql("select * from reporting." + file[1] + " where company_id = :c and driver_id = :d order by "
                                + file[2])
                        .param("c", companyId)
                        .param("d", driverId)
                        .query((ResultSet rs) -> {
                            appendRows(csv, rs);
                            return Boolean.TRUE; // JdbcClient.query(extractor) từ chối kết quả null
                        });
                zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void appendRows(StringBuilder csv, ResultSet rs) throws SQLException {
        var meta = rs.getMetaData();
        int n = meta.getColumnCount();
        for (int i = 1; i <= n; i++) {
            csv.append(i > 1 ? "," : "").append(cell(meta.getColumnLabel(i)));
        }
        csv.append("\r\n");
        while (rs.next()) {
            for (int i = 1; i <= n; i++) {
                Object value = rs.getObject(i);
                csv.append(i > 1 ? "," : "").append(cell(value == null ? "" : String.valueOf(value)));
            }
            csv.append("\r\n");
        }
    }

    /** Ô CSV; chống chèn công thức khi mở bằng Excel (ký tự đầu {@code = + - @}). */
    static String cell(String value) {
        String v = value;
        if (!v.isEmpty() && "=+@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}

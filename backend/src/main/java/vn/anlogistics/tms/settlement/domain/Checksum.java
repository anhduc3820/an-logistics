package vn.anlogistics.tms.settlement.domain;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.TreeMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Chuẩn hoá JSON (khoá sắp theo thứ tự từ điển, số chuẩn hoá biểu diễn) và băm SHA-256 (RPT-02, BR-24). */
public final class Checksum {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private Checksum() {}

    public static String sha256(Object value) {
        return sha256CanonicalJson(MAPPER.writeValueAsString(value));
    }

    public static String sha256CanonicalJson(String rawJson) {
        String canonical = canonicalizeJson(rawJson);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public static String canonicalizeJson(String rawJson) {
        JsonNode root = MAPPER.readTree(rawJson);
        var sb = new StringBuilder(rawJson.length());
        writeCanonical(root, sb);
        return sb.toString();
    }

    private static void writeCanonical(JsonNode node, StringBuilder sb) {
        if (node == null || node.isNull()) {
            sb.append("null");
        } else if (node.isBoolean()) {
            sb.append(node.booleanValue());
        } else if (node.isNumber()) {
            BigDecimal dec = node.decimalValue().stripTrailingZeros();
            if (dec.compareTo(BigDecimal.ZERO) == 0) {
                sb.append("0");
            } else {
                sb.append(dec.toPlainString());
            }
        } else if (node.isString()) {
            sb.append(MAPPER.writeValueAsString(node.stringValue()));
        } else if (node.isArray()) {
            sb.append('[');
            for (int i = 0; i < node.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                writeCanonical(node.get(i), sb);
            }
            sb.append(']');
        } else if (node.isObject()) {
            var sorted = new TreeMap<String, JsonNode>();
            for (var entry : node.properties()) {
                sorted.put(entry.getKey(), entry.getValue());
            }
            sb.append('{');
            boolean first = true;
            for (var entry : sorted.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(MAPPER.writeValueAsString(entry.getKey()));
                sb.append(':');
                writeCanonical(entry.getValue(), sb);
            }
            sb.append('}');
        } else {
            sb.append(MAPPER.writeValueAsString(node.asString()));
        }
    }
}

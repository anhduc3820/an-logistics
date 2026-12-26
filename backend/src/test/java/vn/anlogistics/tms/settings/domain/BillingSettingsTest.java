package vn.anlogistics.tms.settings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.settings.SettingKey;

/** EP-015-T06-AC1: khoá nào {@code settlement} hoặc dữ kiện phát sinh đọc thì phải được đánh dấu (ENG-413). */
class BillingSettingsTest {

    private static final Path MODULES = Path.of("src/main/java/vn/anlogistics/tms");
    private static final Pattern USE = Pattern.compile("SettingKey\\.([A-Z][A-Z_]+)");

    @Test
    void everyKeyReadForStatementsIsMarked() throws Exception {
        var used = new TreeSet<String>();
        collect(MODULES.resolve("settlement"), used);
        collect(MODULES.resolve("execution/application/BillableFactsRecorder.java"), used);
        used.remove("STATEMENT_PHOTO_LINK_DAYS"); // chỉ đổi hạn đường dẫn ảnh, không đổi số liệu

        assertThat(used)
                .contains("BUSINESS_DAY_CUTOFF_TIME")
                .allSatisfy(
                        name -> assertThat(key(name).affectsBilling()).as(name).isTrue());
    }

    @Test
    void otherKeysAreNotMarked() {
        assertThat(SettingKey.STATEMENT_PHOTO_LINK_DAYS.affectsBilling()).isFalse();
        assertThat(SettingKey.SOS_HOTLINE.affectsBilling()).isFalse();
    }

    private static SettingKey<?> key(String name) throws ReflectiveOperationException {
        return (SettingKey<?>) SettingKey.class.getField(name).get(null);
    }

    private static void collect(Path root, TreeSet<String> into) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            for (var file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                var matcher = USE.matcher(Files.readString(file));
                while (matcher.find()) {
                    into.add(matcher.group(1));
                }
            }
        }
    }
}

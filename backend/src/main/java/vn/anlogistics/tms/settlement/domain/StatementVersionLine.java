package vn.anlogistics.tms.settlement.domain;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Một dòng trong bản chụp bất biến {@code settlement.statement_versions.lines} (ADR-13, BR-24). */
public record StatementVersionLine(UUID orderId, @Nullable UUID tripId, List<String> flags, StatementLineData data) {

    public StatementVersionLine {
        flags = flags == null ? List.of() : List.copyOf(flags);
    }
}

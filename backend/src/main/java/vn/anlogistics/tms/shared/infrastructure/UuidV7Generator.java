package vn.anlogistics.tms.shared.infrastructure;

import com.github.f4b6a3.uuid.UuidCreator;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.IdGenerator;

/** UUIDv7 (RFC 9562) bằng uuid-creator (báo cáo công nghệ § 2.1, ADR-14). */
@Component
class UuidV7Generator implements IdGenerator {

    @Override
    public UUID newId() {
        return UuidCreator.getTimeOrderedEpoch();
    }
}

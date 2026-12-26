package vn.anlogistics.tms.masterdata.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.masterdata.MasterdataApi;
import vn.anlogistics.tms.shared.LikePattern;
import vn.anlogistics.tms.shared.PageResult;

/** Lưu trữ {@code masterdata.customers} và {@code masterdata.parties}; cache {@code customer-proof-rules} (MDM-04). */
@Component
public class CustomerStore {

    public record CustomerRow(
            UUID id,
            UUID companyId,
            String code,
            String name,
            @Nullable String taxCode,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable String contactEmail,
            @Nullable String billingAddressText,
            short pickupMinPhotos,
            short deliveryMinPhotos,
            boolean signatureRequired,
            boolean documentPhotoRequired,
            boolean recipientNameRequired,
            boolean paperworkRequired,
            boolean paperworkReturnRequired,
            boolean palletReturnRequired,
            boolean noShare,
            @Nullable Short photoRetentionMonths,
            @Nullable Instant archivedAt,
            long version) {}

    public record PartyRow(
            UUID id,
            UUID companyId,
            UUID customerId,
            @Nullable String code,
            String name,
            String kind,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant archivedAt,
            long version) {}

    public record NotificationSettingsRow(
            UUID customerId, boolean emailEnabled, List<String> emails, List<String> events, long version) {}

    private final JdbcClient jdbc;

    public CustomerStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResult<CustomerRow> listCustomers(
            UUID companyId, @Nullable String search, boolean includeArchived, int page, int size) {
        int clampedSize = Math.min(Math.max(size, 1), 200);
        int clampedPage = Math.max(page, 0);
        var where = new StringBuilder("where company_id = :companyId");
        if (!includeArchived) {
            where.append(" and archived_at is null");
        }
        if (search != null && !search.isBlank()) {
            where.append(" and (name ilike :q or code ilike :q)");
        }
        var countSpec =
                jdbc.sql("select count(*) from masterdata.customers " + where).param("companyId", companyId);
        var itemsSpec = jdbc.sql("""
                        select id, company_id, code, name, tax_code, contact_name, contact_phone, contact_email,
                               billing_address_text, pickup_min_photos, delivery_min_photos, signature_required,
                               document_photo_required, recipient_name_required, paperwork_required,
                               paperwork_return_required, pallet_return_required, no_share, photo_retention_months,
                               archived_at, version
                        from masterdata.customers
                        """ + " " + where + " order by code asc limit :limit offset :offset")
                .param("companyId", companyId)
                .param("limit", clampedSize)
                .param("offset", (long) clampedPage * clampedSize);
        if (search != null && !search.isBlank()) {
            var q = LikePattern.contains(search);
            countSpec = countSpec.param("q", q);
            itemsSpec = itemsSpec.param("q", q);
        }
        long total = countSpec.query(Long.class).single();
        var items = itemsSpec.query(CustomerStore::mapCustomer).list();
        return new PageResult<>(items, clampedPage, clampedSize, total);
    }

    public Optional<CustomerRow> findCustomer(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, code, name, tax_code, contact_name, contact_phone, contact_email,
                               billing_address_text, pickup_min_photos, delivery_min_photos, signature_required,
                               document_photo_required, recipient_name_required, paperwork_required,
                               paperwork_return_required, pallet_return_required, no_share, photo_retention_months,
                               archived_at, version
                        from masterdata.customers
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query(CustomerStore::mapCustomer)
                .optional();
    }

    @Cacheable(
            cacheNames = "customer-proof-rules",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#companyId, #customerId)",
            unless = "#result == null")
    public MasterdataApi.@Nullable CustomerProofRules findProofRules(UUID companyId, UUID customerId) {
        return findCustomer(companyId, customerId)
                .map(c -> new MasterdataApi.CustomerProofRules(
                        c.id(),
                        c.pickupMinPhotos(),
                        c.deliveryMinPhotos(),
                        c.signatureRequired(),
                        c.documentPhotoRequired(),
                        c.recipientNameRequired(),
                        c.paperworkRequired(),
                        c.paperworkReturnRequired(),
                        c.palletReturnRequired(),
                        c.noShare(),
                        c.photoRetentionMonths()))
                .orElse(null);
    }

    public boolean customerCodeExists(UUID companyId, String code, @Nullable UUID excludeId) {
        if (excludeId == null) {
            return jdbc.sql("select exists(select 1 from masterdata.customers where company_id = :c and code = :code)")
                    .param("c", companyId)
                    .param("code", code)
                    .query(Boolean.class)
                    .single();
        }
        return jdbc.sql("""
                        select exists(select 1 from masterdata.customers
                                      where company_id = :c and code = :code and id <> :exclude)""")
                .param("c", companyId)
                .param("code", code)
                .param("exclude", excludeId)
                .query(Boolean.class)
                .single();
    }

    public void insertCustomer(CustomerRow c, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.customers
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             code, name, tax_code, contact_name, contact_phone, contact_email, billing_address_text,
                             pickup_min_photos, delivery_min_photos, signature_required, document_photo_required,
                             recipient_name_required, paperwork_required, paperwork_return_required,
                             pallet_return_required, no_share, photo_retention_months)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :code, :name, :taxCode, :contactName, :contactPhone, :contactEmail, :billingAddress,
                                :pickupMin, :deliveryMin, :sigReq, :docPhotoReq,
                                :recipReq, :pwReq, :pwRetReq, :palletRetReq, :noShare, :photoRetention)""")
                .param("id", c.id())
                .param("companyId", c.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("code", c.code())
                .param("name", c.name())
                .param("taxCode", c.taxCode())
                .param("contactName", c.contactName())
                .param("contactPhone", c.contactPhone())
                .param("contactEmail", c.contactEmail())
                .param("billingAddress", c.billingAddressText())
                .param("pickupMin", c.pickupMinPhotos())
                .param("deliveryMin", c.deliveryMinPhotos())
                .param("sigReq", c.signatureRequired())
                .param("docPhotoReq", c.documentPhotoRequired())
                .param("recipReq", c.recipientNameRequired())
                .param("pwReq", c.paperworkRequired())
                .param("pwRetReq", c.paperworkReturnRequired())
                .param("palletRetReq", c.palletReturnRequired())
                .param("noShare", c.noShare())
                .param("photoRetention", c.photoRetentionMonths())
                .update();
    }

    @CacheEvict(
            cacheNames = "customer-proof-rules",
            key = "T(vn.anlogistics.tms.shared.CacheKeys).company(#c.companyId(), #c.id())")
    public int updateCustomer(CustomerRow c, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update masterdata.customers
                        set code = :code,
                            name = :name,
                            tax_code = :taxCode,
                            contact_name = :contactName,
                            contact_phone = :contactPhone,
                            contact_email = :contactEmail,
                            billing_address_text = :billingAddress,
                            pickup_min_photos = :pickupMin,
                            delivery_min_photos = :deliveryMin,
                            signature_required = :sigReq,
                            document_photo_required = :docPhotoReq,
                            recipient_name_required = :recipReq,
                            paperwork_required = :pwReq,
                            paperwork_return_required = :pwRetReq,
                            pallet_return_required = :palletRetReq,
                            no_share = :noShare,
                            photo_retention_months = :photoRetention,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("code", c.code())
                .param("name", c.name())
                .param("taxCode", c.taxCode())
                .param("contactName", c.contactName())
                .param("contactPhone", c.contactPhone())
                .param("contactEmail", c.contactEmail())
                .param("billingAddress", c.billingAddressText())
                .param("pickupMin", c.pickupMinPhotos())
                .param("deliveryMin", c.deliveryMinPhotos())
                .param("sigReq", c.signatureRequired())
                .param("docPhotoReq", c.documentPhotoRequired())
                .param("recipReq", c.recipientNameRequired())
                .param("pwReq", c.paperworkRequired())
                .param("pwRetReq", c.paperworkReturnRequired())
                .param("palletRetReq", c.palletReturnRequired())
                .param("noShare", c.noShare())
                .param("photoRetention", c.photoRetentionMonths())
                .param("archivedAt", c.archivedAt() == null ? null : Timestamp.from(c.archivedAt()))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", c.companyId())
                .param("id", c.id())
                .param("version", expectedVersion)
                .update();
    }

    public Optional<NotificationSettingsRow> findNotificationSettings(UUID companyId, UUID customerId) {
        return jdbc.sql("""
                        select id, notification_email_enabled, notification_emails, notification_events, version
                        from masterdata.customers
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", customerId)
                .query((rs, n) -> new NotificationSettingsRow(
                        rs.getObject("id", UUID.class),
                        rs.getBoolean("notification_email_enabled"),
                        strings(rs.getArray("notification_emails")),
                        strings(rs.getArray("notification_events")),
                        rs.getLong("version")))
                .optional();
    }

    /** Ghi cấu hình thông báo; trả 0 khi phiên bản đã đổi. Không động tới cache bằng chứng (không liên quan). */
    public int updateNotificationSettings(
            UUID companyId,
            UUID customerId,
            boolean emailEnabled,
            List<String> emails,
            List<String> events,
            long expectedVersion,
            Instant now,
            UUID actorId) {
        return jdbc.sql("""
                        update masterdata.customers
                        set notification_email_enabled = :enabled,
                            notification_emails = cast(:emails as text[]),
                            notification_events = cast(:events as text[]),
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :version""")
                .param("enabled", emailEnabled)
                .param("emails", literal(emails))
                .param("events", literal(events))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", companyId)
                .param("id", customerId)
                .param("version", expectedVersion)
                .update();
    }

    /** Mảng PostgreSQL dạng chữ: mỗi phần tử đặt trong ngoặc kép, thoát \ và ". */
    static String literal(List<String> values) {
        return values.stream()
                .map(v -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(java.util.stream.Collectors.joining(",", "{", "}"));
    }

    private static List<String> strings(java.sql.Array array) throws java.sql.SQLException {
        return array == null ? List.of() : java.util.Arrays.asList((String[]) array.getArray());
    }

    public List<PartyRow> listParties(UUID companyId, UUID customerId, boolean includeArchived) {
        var sql = """
                select id, company_id, customer_id, code, name, kind, contact_name, contact_phone,
                       archived_at, version
                from masterdata.parties
                where company_id = :companyId and customer_id = :customerId""" + (includeArchived ? "" : " and archived_at is null") + " order by name asc";
        return jdbc.sql(sql)
                .param("companyId", companyId)
                .param("customerId", customerId)
                .query(CustomerStore::mapParty)
                .list();
    }

    public Optional<PartyRow> findParty(UUID companyId, UUID customerId, UUID partyId) {
        return jdbc.sql("""
                        select id, company_id, customer_id, code, name, kind, contact_name, contact_phone,
                               archived_at, version
                        from masterdata.parties
                        where company_id = :companyId and customer_id = :customerId and id = :id""")
                .param("companyId", companyId)
                .param("customerId", customerId)
                .param("id", partyId)
                .query(CustomerStore::mapParty)
                .optional();
    }

    public void insertParty(PartyRow p, Instant now, UUID actorId) {
        jdbc.sql("""
                        insert into masterdata.parties
                            (id, company_id, created_at, created_by, updated_at, updated_by, version,
                             customer_id, code, name, kind, contact_name, contact_phone)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                                :customerId, :code, :name, :kind, :contactName, :contactPhone)""")
                .param("id", p.id())
                .param("companyId", p.companyId())
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("customerId", p.customerId())
                .param("code", p.code())
                .param("name", p.name())
                .param("kind", p.kind())
                .param("contactName", p.contactName())
                .param("contactPhone", p.contactPhone())
                .update();
    }

    public int updateParty(PartyRow p, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update masterdata.parties
                        set code = :code,
                            name = :name,
                            kind = :kind,
                            contact_name = :contactName,
                            contact_phone = :contactPhone,
                            archived_at = :archivedAt,
                            updated_at = :now,
                            updated_by = :actor,
                            version = version + 1
                        where company_id = :companyId and customer_id = :customerId and id = :id and version = :version""")
                .param("code", p.code())
                .param("name", p.name())
                .param("kind", p.kind())
                .param("contactName", p.contactName())
                .param("contactPhone", p.contactPhone())
                .param("archivedAt", p.archivedAt() == null ? null : Timestamp.from(p.archivedAt()))
                .param("now", Timestamp.from(now))
                .param("actor", actorId)
                .param("companyId", p.companyId())
                .param("customerId", p.customerId())
                .param("id", p.id())
                .param("version", expectedVersion)
                .update();
    }

    private static CustomerRow mapCustomer(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        Short retention = rs.getObject("photo_retention_months") == null ? null : rs.getShort("photo_retention_months");
        return new CustomerRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("tax_code"),
                rs.getString("contact_name"),
                rs.getString("contact_phone"),
                rs.getString("contact_email"),
                rs.getString("billing_address_text"),
                rs.getShort("pickup_min_photos"),
                rs.getShort("delivery_min_photos"),
                rs.getBoolean("signature_required"),
                rs.getBoolean("document_photo_required"),
                rs.getBoolean("recipient_name_required"),
                rs.getBoolean("paperwork_required"),
                rs.getBoolean("paperwork_return_required"),
                rs.getBoolean("pallet_return_required"),
                rs.getBoolean("no_share"),
                retention,
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }

    private static PartyRow mapParty(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new PartyRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("kind"),
                rs.getString("contact_name"),
                rs.getString("contact_phone"),
                Optional.ofNullable(rs.getTimestamp("archived_at"))
                        .map(Timestamp::toInstant)
                        .orElse(null),
                rs.getLong("version"));
    }
}

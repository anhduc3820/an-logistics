package vn.anlogistics.tms.shared.infrastructure;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import vn.anlogistics.tms.shared.CacheKeys;

/**
 * Redis là cache dùng chung cho mọi máy chủ (ADR-20): JSON, {@code transactionAware()} (chỉ xoá sau commit), khoá theo
 * {@link CacheKeys}, TTL theo bảng ở báo cáo công nghệ § 2.7. Chỉ các cache trong bảng đó được dùng; cache
 * {@code geocode} thêm khi chốt ADR-15 (TTL theo điều khoản nhà cung cấp).
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
class CacheConfig implements CachingConfigurer {

    static final Map<String, Duration> TTL = Map.of(
            "settings", Duration.ofMinutes(10),
            "reason-codes", Duration.ofHours(1),
            "license-class-rules", Duration.ofDays(1),
            "vehicle-types", Duration.ofHours(1),
            "compliance-doc-types", Duration.ofHours(1),
            "customer-proof-rules", Duration.ofHours(1),
            "geocode", Duration.ofHours(1));

    private final MeterRegistry meters;

    CacheConfig(MeterRegistry meters) {
        this.meters = meters;
    }

    @Bean
    CacheManager cacheManager(RedisConnectionFactory connections, @Value("${tms.env}") String env) {
        var base = RedisCacheConfiguration.defaultCacheConfig()
                .disableCachingNullValues()
                .computePrefixWith(name -> CacheKeys.prefix(env, name))
                .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer()));
        var perCache = new java.util.HashMap<String, RedisCacheConfiguration>();
        TTL.forEach((name, ttl) -> perCache.put(name, base.entryTtl(ttl)));
        return RedisCacheManager.builder(connections)
                .cacheDefaults(base)
                .withInitialCacheConfigurations(perCache)
                .disableCreateOnMissingCache()
                .transactionAware()
                .build();
    }

    /**
     * JSON kèm kiểu để đọc ra đúng record (không phải Map). Chỉ cho phép kiểu của hệ thống và vài kiểu chuẩn cần cho
     * danh mục; không cache dữ liệu cá nhân (ADR-20).
     */
    static GenericJacksonJsonRedisSerializer valueSerializer() {
        var types = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("vn.anlogistics.tms.")
                .allowIfSubType(String.class)
                .allowIfSubType(Number.class)
                .allowIfSubType(Boolean.class)
                .allowIfSubType(java.util.UUID.class)
                .allowIfSubType(java.util.Collection.class)
                .allowIfSubType(java.util.Map.class)
                .allowIfSubType("java.time.")
                .allowIfSubTypeIsArray()
                .build();
        return GenericJacksonJsonRedisSerializer.builder()
                .enableDefaultTyping(types)
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler(meters);
    }
}

# Ảnh cơ sở dữ liệu tms-postgres: PostgreSQL 18 + PostGIS 3.6 + pgBackRest (tab 8, ADR-11).
# Dựng từ ảnh postgres chính thức vì postgis/postgis chỉ có bản amd64, còn máy chủ là ARM64 (Đ-33).
# Gói lấy từ kho lưu trữ chính thức của PGDG (apt-archive): kho chính chỉ giữ bản mới nhất (đã lên PostGIS 3.7),
# kho lưu trữ giữ mọi bản nên số ghim dưới đây không làm gãy build. Không đặt USER: entrypoint gốc tự hạ quyền.

# gosu: bản kèm ảnh gốc (1.20, cũng là bản mới nhất) dựng bằng Go cũ, còn lỗ hổng thư viện chuẩn đã có bản vá,
# nên dựng lại đúng commit của 1.20 bằng Go mới (Đ-33). Mã nguồn được Go kiểm bằng cơ sở dữ liệu checksum.
FROM --platform=$BUILDPLATFORM golang:1.27.4-trixie@sha256:0265811751813d84b20ece57dc7af6c2f9832595c5e8dc3d138f05aca9f9bf28 AS gosu
ARG TARGETARCH
RUN CGO_ENABLED=0 GOARCH="$TARGETARCH" go install -trimpath -ldflags '-d -w' \
        github.com/tianon/gosu@29b939aa5bd4dc588af765b8248f6e39150d2565 \
    && find /go/bin -type f -name gosu -exec cp {} /gosu \; \
    && test -x /gosu

FROM postgres:18-trixie@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328

# ca-certificates: pgBackRest nói chuyện với S3 qua TLS; không ghim để nhận bản vá chứng chỉ gốc.
# libzstd1, zstd: có sẵn trong ảnh gốc, nâng lên bản vá của CVE-2026-124851 (tab 7: lỗ hổng có bản vá thì chặn).
# hadolint ignore=DL3008
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates libzstd1 zstd \
    && echo 'deb [ signed-by=/usr/local/share/keyrings/postgres.gpg.asc ] https://apt-archive.postgresql.org/pub/repos/apt trixie-pgdg-archive main' \
        > /etc/apt/sources.list.d/pgdg-archive.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends \
        'postgresql-18-postgis-3=3.6.*' \
        'postgresql-18-postgis-3-scripts=3.6.*' \
        'pgbackrest=2.60.1-*' \
    && rm -rf /var/lib/apt/lists/* /etc/apt/sources.list.d/pgdg-archive.list \
    && install -d -o postgres -g postgres -m 0750 /var/spool/pgbackrest

COPY --from=gosu /gosu /usr/local/bin/gosu
COPY initdb/ /docker-entrypoint-initdb.d/
COPY pgbackrest.conf /etc/pgbackrest/pgbackrest.conf

ENV PGBACKREST_STANZA=tms

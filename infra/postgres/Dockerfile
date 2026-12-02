# Ảnh cơ sở dữ liệu tms-postgres: PostgreSQL 18 + PostGIS 3.6 + pgBackRest (tab 8, ADR-11).
# Dựng từ ảnh postgres chính thức vì postgis/postgis chỉ có bản amd64, còn máy chủ là ARM64 (Đ-33).
# Gói lấy từ kho PGDG đã cấu hình sẵn trong ảnh gốc. PGDG chỉ giữ bản mới nhất: build báo không tìm thấy
# phiên bản thì nâng số ghim dưới đây. Không đặt USER: entrypoint gốc tự hạ quyền.
FROM postgres:18-trixie@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328

# ca-certificates: pgBackRest nói chuyện với S3 qua TLS; không ghim để nhận bản vá chứng chỉ gốc.
# hadolint ignore=DL3008
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        ca-certificates \
        'postgresql-18-postgis-3=3.6.*' \
        'postgresql-18-postgis-3-scripts=3.6.*' \
        'pgbackrest=2.60.1-*' \
    && rm -rf /var/lib/apt/lists/* \
    && install -d -o postgres -g postgres -m 0750 /var/spool/pgbackrest

COPY initdb/ /docker-entrypoint-initdb.d/
COPY pgbackrest.conf /etc/pgbackrest/pgbackrest.conf

ENV PGBACKREST_STANZA=tms

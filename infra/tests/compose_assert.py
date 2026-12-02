"""Ràng buộc của infra/compose.yaml, đọc từ `docker compose config --format json`."""

import json
import sys

services = json.load(open(sys.argv[1], encoding="utf-8"))["services"]
failures = []


def check(what, ok):
    print(("ok   " if ok else "FAIL ") + what)
    if not ok:
        failures.append(what)


check("bốn dịch vụ", set(services) == {"caddy", "app", "db", "redis"})
check("chỉ Caddy mở cổng", [n for n, s in services.items() if s.get("ports")] == ["caddy"])
check("Caddy chỉ mở 80 và 443", sorted(str(p["published"]) for p in services["caddy"]["ports"]) == ["443", "80"])

for name, service in services.items():
    logging = service.get("logging", {})
    options = logging.get("options", {})
    check(f"{name}: log driver awslogs, không chặn ứng dụng",
          logging.get("driver") == "awslogs" and options.get("mode") == "non-blocking")
    check(f"{name}: log group riêng", options.get("awslogs-group") == f"/tms/staging/{name}")
    check(f"{name}: tự khởi động lại", service.get("restart") == "unless-stopped")
    check(f"{name}: có giới hạn bộ nhớ", bool(service.get("mem_limit")))

redis = services["redis"]["command"]
pairs = dict(zip(redis[1::2], redis[2::2]))
check("redis: có mật khẩu", bool(pairs.get("--requirepass")))
check("redis: không lưu đĩa", pairs.get("--save") == "" and pairs.get("--appendonly") == "no")
check("redis: maxmemory và allkeys-lru", bool(pairs.get("--maxmemory")) and pairs.get("--maxmemory-policy") == "allkeys-lru")
check("redis: không gắn volume", not services["redis"].get("volumes"))

db = services["db"]
command = " ".join(db["command"])
check("db: pgdata gắn ở /var/lib/postgresql (PostgreSQL 18)",
      any(v.get("target") == "/var/lib/postgresql" and v.get("source") == "pgdata" for v in db["volumes"]))
for setting in ["archive_mode=on", "archive_timeout=900", "archive_command=pgbackrest --stanza=tms archive-push %p",
                "max_connections=50", "work_mem=16MB", "log_statement=none", "log_min_error_statement=panic",
                "log_error_verbosity=terse", "log_min_duration_statement=-1"]:
    check(f"db: {setting}", setting in command)

app = services["app"]
java = app["environment"].get("JAVA_TOOL_OPTIONS", "")
check("app: tham số JVM", "-Xmx" in java and "-XX:+ExitOnOutOfMemoryError" in java and "-XX:+UseCompactObjectHeaders" in java)
check("app: không nhận mật khẩu siêu người dùng", app["environment"].get("POSTGRES_PASSWORD") == "")
check("app: không nhận mật khẩu chỉ đọc", app["environment"].get("TMS_READONLY_PASSWORD") == "")
check("app: healthcheck /actuator/health", "/actuator/health" in " ".join(app["healthcheck"]["test"]))
check("app: chờ db khoẻ", app["depends_on"]["db"]["condition"] == "service_healthy")
check("app: không chờ redis khoẻ (chỉ là cache)", app["depends_on"]["redis"]["condition"] == "service_started")

sys.exit(1 if failures else 0)

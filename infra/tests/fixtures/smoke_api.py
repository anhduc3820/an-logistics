"""API và S3 giả cho smoke.test.sh: python3 smoke_api.py <file ghi cổng> <file nhật ký> <tình huống>.

Tình huống: ok, upload-refused (S3 trả 403), export-failed, export-slow (việc xuất không bao giờ xong),
download-refused, no-settings-permission (tài khoản văn phòng không có settings.manage).
"""

import hashlib
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

port_file, log_file, mode = sys.argv[1:4]
COMPANY = "0193a6d1-0000-7000-8000-000000000001"
JOB = "0193a6d1-0000-7000-8000-000000000002"
expected_sha = {}


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, body=None, headers=()):
        data = body if isinstance(body, bytes) else json.dumps(body, separators=(",", ":")).encode()
        self.send_response(status)
        for name, value in headers:
            self.send_header(name, value)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def body(self):
        return self.rfile.read(int(self.headers.get("Content-Length") or 0))

    def base(self):
        return f"http://127.0.0.1:{self.server.server_address[1]}"

    def note(self):
        with open(log_file, "a", encoding="utf-8") as log:
            log.write(f"{self.command} {self.path}\n")

    def job(self):
        status = {"export-failed": "FAILED", "export-slow": "RUNNING"}.get(mode, "DONE")
        return {"id": JOB, "jobId": JOB, "status": status}

    def do_GET(self):
        self.note()
        path = self.path.partition("?")[0]
        if path == "/actuator/health":
            return self.reply(200, {"status": "UP"})
        if path == "/s3/export.xlsx":
            return self.reply(403, b"") if mode == "download-refused" else self.reply(200, b"PK\x03\x04fake")
        if "SESSION=s1" not in (self.headers.get("Cookie") or ""):
            return self.reply(401, {})
        if path == "/api/v1/me":
            return self.reply(200, {"companyId": COMPANY})
        if path == "/api/v1/settings":
            return self.reply(200, [])
        if path == "/api/v1/integrations":
            if mode == "no-settings-permission":
                return self.reply(403, {"code": "FORBIDDEN"})
            return self.reply(200, [{"name": "PUSH", "state": "OFF"}, {"name": "EMAIL", "state": "ON"}])
        if path == "/api/v1/orders/export":
            return self.reply(200, self.job())
        if path == f"/api/v1/exports/{JOB}":
            job = self.job()
            if job["status"] == "DONE":
                job["downloadUrl"] = f"{self.base()}/s3/export.xlsx?X-Amz-Signature=SIGNED"
            return self.reply(200, job)
        return self.reply(404, {})

    def do_POST(self):
        self.note()
        body = self.body()
        if self.path == "/api/v1/auth/login":
            cookies = [("Set-Cookie", "SESSION=s1; Path=/"), ("Set-Cookie", "XSRF-TOKEN=x1; Path=/")]
            return self.reply(200, {}, cookies)
        # như SecurityConfig: đã có phiên thì POST phải gửi lại mã CSRF
        if self.headers.get("X-XSRF-TOKEN") != "x1":
            return self.reply(403, {"code": "FORBIDDEN"})
        if self.path == "/api/v1/driver/events:batch":
            return self.reply(200, {})
        if self.path == "/api/v1/driver/uploads":
            request = json.loads(body)
            expected_sha["value"] = request["sha256"]
            with open(log_file, "a", encoding="utf-8") as log:
                log.write(f"KEY {request['key']}\n")
            url = f"{self.base()}/s3/photo.jpg?X-Amz-Signature=SIGNED"
            return self.reply(200, {"url": url, "headers": {"Content-Type": request["contentType"]}})
        return self.reply(404, {})

    def do_PUT(self):
        self.note()
        body = self.body()
        ok = self.headers.get("Content-Type") == "image/jpeg"
        ok = ok and hashlib.sha256(body).hexdigest() == expected_sha.get("value")
        return self.reply(200 if ok and mode != "upload-refused" else 403, b"")

    def log_message(self, *args):
        pass


server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
with open(port_file, "w", encoding="utf-8") as out:
    out.write(str(server.server_address[1]))
server.serve_forever()

// In dung lượng nén của lần tải đầu (JS và CSS mà index.html nạp ngay) của hai ứng dụng (ENG-607).
// Không tính phông chữ, ảnh và phần nạp khi cần. Chạy sau khi build: node infra/ci/first-load-size.mjs
import { readFileSync } from "node:fs";
import { gzipSync } from "node:zlib";

const apps = [
  { name: "admin", base: "/" },
  { name: "driver", base: "/driver/" },
];

for (const { name, base } of apps) {
  const dist = new URL(`../../frontend/apps/${name}/dist/`, import.meta.url);
  const html = readFileSync(new URL("index.html", dist), "utf8");
  const files = [...html.matchAll(/(?:src|href)="([^"]+\.(?:js|css))"/g)].map(
    (m) => m[1],
  );
  if (files.length === 0) {
    throw new Error(`Không thấy tệp JS hoặc CSS trong index.html của ${name}`);
  }
  const bytes = files
    .map(
      (file) =>
        gzipSync(readFileSync(new URL(file.slice(base.length), dist))).length,
    )
    .reduce((sum, size) => sum + size, 0);
  console.log(
    `Lần tải đầu ${name}: ${Math.round(bytes / 1024)} KB nén gzip (${files.length} tệp)`,
  );
}

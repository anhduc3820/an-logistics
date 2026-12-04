import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import openapiTS, { astToString } from 'openapi-typescript';
import { parse } from 'yaml';

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const pkgDir = path.resolve(scriptDir, '..');
const openApiPath = path.resolve(pkgDir, '../../../api/openapi.yaml');
const outPath = path.resolve(pkgDir, 'src/generated/schema.d.ts');

/**
 * openapi-typescript 7.x quét mọi khoá tên `allOf` / `anyOf` trong toàn bộ tài liệu OpenAPI (kể cả trong
 * extension `x-permission: { allOf: ["fleet.read"] }`) như thể đó là JSON Schema object. Loại bỏ `x-permission`
 * trong bộ nhớ trước khi sinh TypeScript để không đụng vào `api/openapi.yaml`.
 */
function stripCustomExtensions(node) {
  if (Array.isArray(node)) {
    return node.map(stripCustomExtensions);
  }
  if (node && typeof node === 'object') {
    const clean = {};
    for (const [key, value] of Object.entries(node)) {
      if (key === 'x-permission') {
        continue;
      }
      clean[key] = stripCustomExtensions(value);
    }
    return clean;
  }
  return node;
}

const rawYaml = fs.readFileSync(openApiPath, 'utf8');
const parsed = stripCustomExtensions(parse(rawYaml));
const ast = await openapiTS(parsed);
const content =
  '/* eslint-disable */\n' +
  '// Tự động sinh từ api/openapi.yaml bằng `pnpm gen:api` — không sửa tay.\n\n' +
  astToString(ast);

fs.mkdirSync(path.dirname(outPath), { recursive: true });
fs.writeFileSync(outPath, content, 'utf8');
console.log(`Đã sinh ${path.relative(pkgDir, outPath)} từ api/openapi.yaml`);

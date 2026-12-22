import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import { Script } from "node:vm";

const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), "../..");

const outputs = [
  "PBR-WEB/index.html",
  "PBR-WEB/dist/Seamless-Studio-PBR.html",
  "PBR-HTML/index.html"
];
const html = await Promise.all(outputs.map(path => readFile(resolve(repoRoot, path), "utf8")));
assert.ok(html[0].length > 1_000_000, "Standalone application should include the complete editor payload.");
for (let index = 1; index < html.length; index += 1) {
  assert.equal(html[index], html[0], outputs[index] + " must be byte-identical to PBR-WEB/index.html.");
}
assert.doesNotMatch(html[0], /SINGLE_FILE|data-icon-slot=/, "No build marker or unfilled icon slot may remain.");
assert.doesNotMatch(html[0], /<script[^>]+src\\s*=|<link[^>]+stylesheet|https?:\\/\\//i, "Standalone HTML must not depend on external assets.");
assert.equal((html[0].match(/data:image\\/png;base64,/g) || []).length, 49, "All 49 generated PNG icon masks must be embedded.");

const scripts = [...html[0].matchAll(/<script\\b[^>]*>([\\s\\S]*?)<\\/script>/gi)]
  .map(match => match[1])
  .filter(source => source.trim());
assert.ok(scripts.length >= 1, "The complete app must have an inline application script.");
for (const [index, source] of scripts.entries()) {
  new Script(source, { filename: "standalone-inline-" + index + ".js" });
}
console.log("PASS: all three standalone HTML outputs are byte-identical, self-contained and syntactically valid.");

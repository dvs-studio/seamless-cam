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

assert.ok(html[0].length > 1_000_000, "Standalone application should contain the full editor payload.");
for (let index = 1; index < html.length; index += 1) {
  assert.equal(html[index], html[0], outputs[index] + " must be byte-identical to PBR-WEB/index.html.");
}

const standalone = html[0];
assert.ok(!standalone.includes("SINGLE_FILE"), "No build marker may remain.");
assert.ok(!standalone.includes("data-icon-slot="), "No unfilled icon slot may remain.");
assert.ok(!standalone.includes("<script src="), "The app must not load external scripts.");
assert.ok(!standalone.includes('<link rel="stylesheet"'), "The app must not load external stylesheets.");
assert.ok(!standalone.includes("http://") && !standalone.includes("https://"), "The app must not reference remote assets.");
assert.equal(standalone.split("data:image/png;base64,").length - 1, 49, "All 49 icon placements must be inlined.");

const scriptStart = standalone.indexOf("<script>");
const scriptEnd = standalone.indexOf("</script>", scriptStart);
assert.ok(scriptStart >= 0 && scriptEnd > scriptStart, "The complete app must have an inline application script.");
const scriptSource = standalone.slice(scriptStart + "<script>".length, scriptEnd);
new Script(scriptSource, { filename: "pbr-web-standalone-inline.js" });

console.log("PASS: all three standalone HTML outputs are byte-identical, self-contained and syntactically valid.");

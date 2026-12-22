import { readFile, mkdir, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const templatePath = path.join(root, "src", "index.template.html");
const rootOutput = path.join(root, "index.html");
const distOutput = path.join(root, "dist", "Seamless-Studio-PBR.html");
const pbrHtmlOutput = path.resolve(root, "..", "PBR-HTML", "index.html");

const [htmlSource, css, core, preview, app] = await Promise.all([
  readFile(templatePath, "utf8"),
  readFile(path.join(root, "src", "app.css"), "utf8"),
  readFile(path.join(root, "src", "pbr-core.js"), "utf8"),
  readFile(path.join(root, "src", "gl-preview.js"), "utf8"),
  readFile(path.join(root, "src", "app.js"), "utf8")
]);

for (const marker of ["<!-- SINGLE_FILE_STYLES -->", "<!-- SINGLE_FILE_SCRIPT -->"]) {
  if (htmlSource.split(marker).length !== 2) {
    throw new Error("Expected exactly one build marker: " + marker);
  }
}

let html = htmlSource.replace("<!-- SINGLE_FILE_STYLES -->", "<style>\n" + css + "\n</style>");
const slots = [...html.matchAll(/<span data-icon-slot="([a-z0-9-]+)"><\/span>/g)];
const requiredIcons = [...new Set(slots.map(match => match[1]))];
const EXPECTED_ICON_SLOTS = 49;
if (slots.length !== EXPECTED_ICON_SLOTS || requiredIcons.length === 0) {
  throw new Error("Expected exactly " + EXPECTED_ICON_SLOTS + " generated icon placements; found " + slots.length + " placements / " + requiredIcons.length + " unique PNG assets.");
}
const iconsDir = path.join(root, "assets", "icons");

for (const name of requiredIcons) {
  const iconPath = path.join(iconsDir, name + ".png");
  let png;
  try {
    png = await readFile(iconPath);
  } catch {
    throw new Error("Missing generated icon PNG for slot: " + name);
  }
  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  if (png.length < 26 || !png.subarray(0, 8).equals(signature)) {
    throw new Error("Invalid PNG signature for icon: " + name);
  }
  const width = png.readUInt32BE(16);
  const height = png.readUInt32BE(20);
  const colourType = png[25];
  if (width !== height || width < 64 || width > 512 || height < 64 || height > 512) {
    throw new Error("Icon must be a square PNG between 64 and 512 pixels: " + name);
  }
  if (colourType !== 4 && colourType !== 6) {
    throw new Error("Icon PNG must contain an alpha channel (grayscale-alpha or RGBA): " + name);
  }
  if (png.length > 256 * 1024) {
    throw new Error("Icon PNG exceeds 256 KiB production limit: " + name);
  }
  const dataUri = "data:image/png;base64," + png.toString("base64");
  const markup = '<span class="icon-mask" aria-hidden="true" style="--icon-mask: url(' + dataUri + ')"></span>';
  html = html.replaceAll('<span data-icon-slot="' + name + '"></span>', markup);
}

const script = [core, preview, app].join("\n;\n");
html = html.replace("<!-- SINGLE_FILE_SCRIPT -->", "<script>\n" + script + "\n</script>");

if (html.includes("SINGLE_FILE_STYLES") || html.includes("SINGLE_FILE_SCRIPT") || html.includes("data-icon-slot=")) {
  throw new Error("Unresolved one-file build marker or icon slot remains.");
}
if (/<script[^>]+src\s*=|<link[^>]+stylesheet|@import\s+url|https?:\/\//i.test(html)) {
  throw new Error("The standalone HTML contains an external or sibling-file dependency.");
}
if (/(?<![a-zA-Z0-9_])url\(\s*['"]?(?!data:|#)/i.test(html)) {
  throw new Error("The standalone HTML contains a non-inline CSS URL reference.");
}

await Promise.all([
  mkdir(path.dirname(distOutput), { recursive: true }),
  mkdir(path.dirname(pbrHtmlOutput), { recursive: true })
]);
await Promise.all([
  writeFile(rootOutput, html, "utf8"),
  writeFile(distOutput, html, "utf8"),
  writeFile(pbrHtmlOutput, html, "utf8")
]);
console.log("Built self-contained " + rootOutput);
console.log("Built self-contained " + distOutput);
console.log("Built self-contained " + pbrHtmlOutput);
console.log("Embedded icon placements: " + slots.length + "; unique PNG assets: " + requiredIcons.length + "; unresolved slots: " + (html.match(/data-icon-slot=/g) || []).length);

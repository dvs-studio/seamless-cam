import { readFile, readdir, mkdir, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const output = path.join(root, "dist", "Seamless-Studio-PBR.html");
const [htmlSource, css, core, preview, app] = await Promise.all([
  readFile(path.join(root, "index.html"), "utf8"),
  readFile(path.join(root, "src", "app.css"), "utf8"),
  readFile(path.join(root, "src", "pbr-core.js"), "utf8"),
  readFile(path.join(root, "src", "gl-preview.js"), "utf8"),
  readFile(path.join(root, "src", "app.js"), "utf8")
]);

let html = htmlSource.replace("<!-- SINGLE_FILE_STYLES -->", "<style>\n" + css + "\n</style>");
const iconsDir = path.join(root, "assets", "icons");
const iconFiles = await readdir(iconsDir);
for (const file of iconFiles.filter(name => name.endsWith(".svg"))) {
  const name = path.basename(file, ".svg");
  const svg = await readFile(path.join(iconsDir, file), "utf8");
  if (/<script\b|on\w+\s*=|foreignObject|javascript:/i.test(svg)) {
    throw new Error("Unsafe SVG content in " + file);
  }
  html = html.replaceAll('<span data-icon-slot="' + name + '"></span>', svg.trim());
}
const script = [core, preview, app].join("\n;\n");
html = html.replace("<!-- SINGLE_FILE_SCRIPT -->", "<script>\n" + script + "\n</script>");
if (html.includes("SINGLE_FILE_STYLES") || html.includes("SINGLE_FILE_SCRIPT") || html.includes("data-icon-slot=")) {
  throw new Error("Unresolved one-file build marker remains.");
}
if (/https?:\/\/|src\s*=\s*["']https?:/i.test(html)) {
  throw new Error("The offline HTML output contains an external HTTP(S) reference.");
}
await mkdir(path.dirname(output), { recursive: true });
await writeFile(output, html, "utf8");
console.log("Built " + output);

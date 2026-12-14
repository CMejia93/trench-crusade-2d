// BUILDER-16: merge the TemplateWorkbench output (engine/build/workbench/generated.json) into templates.json, replacing entries with the same id and
// keeping the file sorted by id, in the data files' round-trip format (indent 1, trailing newline). Usage: node tools/merge-templates.cjs [generated.json]
const fs = require("fs");
const file = "engine/src/main/resources/data/v1.1/templates.json";
const gen = JSON.parse(fs.readFileSync(process.argv[2] || "engine/build/workbench/generated.json", "utf8"));
const o = JSON.parse(fs.readFileSync(file, "utf8"));
const byId = new Map(o.items.map(t => [t.id, t]));
for (const t of gen) byId.set(t.id, t);
o.items = [...byId.values()].sort((a, b) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
fs.writeFileSync(file, JSON.stringify(o, null, 1) + "\n");
console.log(`${gen.length} merged, ${o.items.length} templates`);

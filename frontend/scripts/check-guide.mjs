// 手引き（src/guide）が、画面と食い違っていないかを調べる。`npm run check:guide`
// - 「」で囲んだボタンや欄の名前が、画面のコードにあるか
// - 職種の手引きが指す説明があるか
// - UC-001～UC-089 と S01～S43 のすべてに、説明があるか
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

const SRC = fileURLToPath(new URL("../src/", import.meta.url));
const problems = [];

const areas = readdirSync(join(SRC, "guide/articles")).filter((name) => name !== "index.ts");
const modules = await Promise.all(areas.map((name) => import(join(SRC, "guide/articles", name))));
const articles = modules.flatMap((module) => Object.values(module).flat());
const { ROLE_GUIDES } = await import(join(SRC, "guide/roles.ts"));

const slugs = new Set(articles.map((article) => article.slug));
if (slugs.size !== articles.length) problems.push("同じ slug の説明が二つある");
for (const { role, flow, first } of ROLE_GUIDES) {
  for (const { article } of [...flow, ...first]) {
    if (!slugs.has(article)) problems.push(`${role}の手引きが指す説明がない：${article}`);
  }
}

const covered = new Set(articles.flatMap((article) => [...article.covers, ...article.screens]));
const ids = (prefix, digits, last) =>
  Array.from({ length: last }, (_, index) => prefix + String(index + 1).padStart(digits, "0"));
for (const id of [...ids("UC-", 3, 89), ...ids("S", 2, 43)]) {
  if (!covered.has(id)) problems.push(`説明がない：${id}`);
}

/** コメントを除いた、画面のコード */
const screens = readdirSync(SRC, { recursive: true, withFileTypes: true })
  .filter((entry) => entry.isFile() && /\.tsx?$/.test(entry.name))
  .map((entry) => join(entry.parentPath, entry.name))
  .filter((path) => !/src\/(guide|gql|fake)\//.test(path))
  .map((path) => readFileSync(path, "utf8").replace(/\/\*[\s\S]*?\*\/|^\s*\/\/.*$/gm, ""))
  .join("\n")
  .replace(/\s+/g, " ");
const texts = (value) => (typeof value === "string" ? [value] : value ? Object.values(value).flatMap(texts) : []);
for (const [name, value] of [
  ...articles.map((article) => [article.slug, article]),
  ...ROLE_GUIDES.map((guide) => [guide.role, guide]),
]) {
  for (const [, label] of texts(value)
    .join("\n")
    .matchAll(/「([^」]+)」/g)) {
    if (!screens.includes(label)) problems.push(`画面にない名前（${name}）：「${label}」`);
  }
}

if (problems.length > 0) {
  console.error(problems.join("\n"));
  process.exit(1);
}
console.log(`説明 ${articles.length} 件、職種 ${ROLE_GUIDES.length} 件。食い違いはありません`);

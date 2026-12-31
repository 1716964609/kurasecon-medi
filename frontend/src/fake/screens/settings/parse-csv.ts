import { YES, type FormField, type FormValues } from "@/components/form-dialog";

/** 1 行目を項目の名前とみなして読む。登録できない行は、理由を付けて返す（UC-010 の A1） */
export function parseCsv(text: string, fields: FormField[]) {
  const lines = text
    .replace(/^\uFEFF/, "")
    .split(/\r?\n/)
    .map((line) => line.split(",").map((cell) => cell.replace(/^"|"$/g, "").trim()));
  const header = lines[0] ?? [];
  const errors: string[] = [];
  const records: { line: number; values: FormValues }[] = [];

  const missing = fields.filter((field) => field.required && !header.includes(field.label)).map((field) => field.label);
  if (missing.length > 0) return { records, errors: [`1 行目に「${missing.join("、")}」がありません。`] };

  lines.slice(1).forEach((cells, index) => {
    if (cells.every((cell) => cell === "")) return;
    const line = index + 2;
    const values: FormValues = {};
    let reason: string | undefined;
    for (const field of fields) {
      const cell = cells[header.indexOf(field.label)] ?? "";
      if (field.required && !cell) reason ??= `${field.label}がありません。`;
      if (cell && field.type === "select" && !field.options?.includes(cell))
        reason ??= `${field.label}の「${cell}」は使えません。`;
      if (cell && field.type === "number" && Number.isNaN(Number(cell)))
        reason ??= `${field.label}は数字にしてください。`;
      if (cell && field.type === "date" && !/^\d{4}-\d{2}-\d{2}$/.test(cell))
        reason ??= `${field.label}は 2027-03-09 の形にしてください。`;
      values[field.name] = field.type === "check" ? (cell === YES ? YES : "") : cell;
    }
    if (reason) errors.push(`${line} 行目：${reason}`);
    else records.push({ line, values });
  });
  return { records, errors };
}

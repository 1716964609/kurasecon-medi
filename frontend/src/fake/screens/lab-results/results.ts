import type { FakeData } from "@/fake/data";
import type { LabTestItem, LabTestResult, Order, Patient } from "@/fake/types";

const UNCATEGORIZED = "未分類";

export type LabTestOrderRecord = Order & { kind: "検体検査" };

/** オーダーした項目のうち、結果を入れるもの。親項目には入れず、子項目に入れる（BR-241） */
export function resultItemsOf(data: FakeData, order: LabTestOrderRecord): LabTestItem[] {
  return order.tests.flatMap((name) => {
    const children = data.labTestItems.filter((item) => item.parent === name);
    if (children.length > 0) return children;
    return data.labTestItems.find((item) => item.name === name) ?? { name, group: "その他" };
  });
}

/** 結果の分類ごとに分ける。分類のないものは最後にまとめる（BR-242） */
export function groupByCategory(data: FakeData, items: LabTestItem[]) {
  const order = data.labTestItems.map((item) => item.name);
  const sorted = [...new Map(items.map((item) => [item.name, item])).values()].sort(
    (a, b) => order.indexOf(a.name) - order.indexOf(b.name),
  );
  const categories = [...new Set(sorted.flatMap((item) => item.resultCategory ?? [])), UNCATEGORIZED];
  return categories
    .map((category) => ({
      category,
      items: sorted.filter((item) => (item.resultCategory ?? UNCATEGORIZED) === category),
    }))
    .filter((group) => group.items.length > 0);
}

const rangeOf = (item: LabTestItem, patient: Patient) =>
  patient.sex === "不明" ? undefined : item.range?.[patient.sex];

/** 数字でない値と、基準値のない項目は判定しない（BR-243） */
export function judgeResult(item: LabTestItem, value: string, patient: Patient): LabTestResult["flag"] {
  const range = rangeOf(item, patient);
  if (!range || value.trim() === "" || Number.isNaN(Number(value))) return undefined;
  if (range.high !== undefined && Number(value) > range.high) return "H";
  if (range.low !== undefined && Number(value) < range.low) return "L";
  return undefined;
}

export function rangeLabel(item: LabTestItem, patient: Patient) {
  const range = rangeOf(item, patient);
  return range ? `${range.low ?? ""}～${range.high ?? ""}` : "―";
}

/** 結果を足す、または直す。直したときは前の値を残す（BR-245） */
export function saveResults(
  data: FakeData,
  order: LabTestOrderRecord,
  patient: Patient,
  values: { item: string; value: string; comment?: string }[],
  source: LabTestResult["source"],
): Pick<FakeData, "labResults"> {
  let results: LabTestResult[] = data.labResults;
  let id = Math.max(0, ...results.map((r) => Number(r.id)));
  for (const { item: name, value, comment } of values) {
    const item = data.labTestItems.find((i) => i.name === name) ?? { name, group: "" };
    const current = results.find((r) => r.orderId === order.id && r.item === name);
    const entered = {
      value,
      comment: comment || undefined,
      flag: judgeResult(item, value, patient),
      source,
      by: data.currentStaff,
      at: data.now,
    };
    if (!current) {
      results = [
        ...results,
        { ...entered, id: String(++id), orderId: order.id, patientId: patient.id, item: name, revisions: [] },
      ];
    } else if (current.value !== value || (current.comment ?? "") !== (comment ?? "")) {
      const before = { value: current.value, by: current.by, at: current.at };
      results = results.map((r) =>
        r.id === current.id ? { ...r, ...entered, revisions: [...r.revisions, before] } : r,
      );
    }
  }
  return { labResults: results };
}

/** 検査した日の新しい順に、患者の検体検査を並べる */
export function labOrdersOf(data: FakeData, patient: Patient, today: string): LabTestOrderRecord[] {
  return data.orders
    .filter(
      (o): o is LabTestOrderRecord =>
        o.patientId === patient.id &&
        o.kind === "検体検査" &&
        !!o.startDate &&
        o.startDate <= today &&
        !["取消済", "取消確認済"].includes(o.status),
    )
    .sort((a, b) => b.startDate!.localeCompare(a.startDate!));
}

/** 検査会社のファイルの 1 行（UC-076 の A1、A2） */
export type ImportedRow = {
  line: number;
  orderId: string;
  item: string;
  value: string;
  comment: string;
  /** 登録できない理由 */
  reason?: string;
};

export const IMPORT_HEADER = ["オーダー番号", "検査の名称", "値", "コメント"];

export function readResultFile(data: FakeData, text: string): ImportedRow[] {
  const lines = text.replace(/^\uFEFF/, "").split(/\r?\n/);
  return lines.slice(1).flatMap((row, index): ImportedRow[] => {
    if (!row.trim()) return [];
    const [orderId = "", item = "", value = "", comment = ""] = row.split(",").map((cell) => cell.trim());
    const order = data.orders.find((o) => o.id === orderId);
    const reason =
      order?.kind !== "検体検査"
        ? "この番号の検体検査がありません。"
        : order.status !== "有効"
          ? `オーダーが「${order.status}」です。`
          : !resultItemsOf(data, order).some((i) => i.name === item)
            ? "このオーダーにない項目です。"
            : value === ""
              ? "値がありません。"
              : undefined;
    return [{ line: index + 2, orderId, item, value, comment, reason }];
  });
}

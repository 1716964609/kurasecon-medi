import type { DpcFilesInput, NationalMasterFilesInput } from "@/gql/graphql";
import { parseCsv } from "@/lib/csv";

// 国のマスターのファイルの列（UC-004、UC-008）。1 行目は、この見出しにする

type Column = {
  header: string;
  name: string;
  /** 省くと文字。decimal は、小数をそのまま文字で渡す */
  type?: "number" | "decimal" | "flag";
  options?: string[];
  required?: boolean;
};
export type FileKind = { label: string; key: string; columns: Column[] };

const DOSAGE_FORMS = ["内用", "外用", "注射", "歯科"];

export const NATIONAL_FILES: (FileKind & { key: Exclude<keyof NationalMasterFilesInput, "name" | "effectiveFrom"> })[] =
  [
    {
      label: "点数",
      key: "procedures",
      columns: [
        { header: "診療行為コード", name: "code", required: true },
        { header: "名称", name: "name", required: true },
        { header: "点数", name: "points", type: "decimal", required: true },
        { header: "点数の意味", name: "pointType", options: ["点数", "金額", "割合加算", "割合減算"] },
        { header: "診療識別", name: "categoryCode", required: true },
        { header: "区分番号", name: "sectionCode" },
        { header: "DPC に含まれる", name: "isDpcBundled", type: "flag" },
        { header: "きざみ値の下限", name: "stepFrom", type: "number" },
        { header: "きざみ値の上限", name: "stepTo", type: "number" },
        { header: "きざみ値", name: "stepSize", type: "number" },
        { header: "きざみ点数", name: "stepPoints", type: "decimal" },
      ],
    },
    {
      label: "医薬品",
      key: "medicines",
      columns: [
        { header: "医薬品コード", name: "code", required: true },
        { header: "名称", name: "name", required: true },
        { header: "単位", name: "unit", required: true },
        { header: "薬価", name: "price", type: "decimal", required: true },
        { header: "剤形", name: "dosageForm", options: DOSAGE_FORMS, required: true },
        { header: "麻薬", name: "isNarcotic", type: "flag" },
        { header: "後発品のある先発品", name: "isOriginalWithGeneric", type: "flag" },
        { header: "投薬日数の上限", name: "maxDays", type: "number" },
        { header: "リフィル可", name: "isRefillable", type: "flag" },
        { header: "在宅自己注射", name: "isSelfInjectable", type: "flag" },
        { header: "バイオ後続品", name: "isBiosimilar", type: "flag" },
      ],
    },
    {
      label: "器材",
      key: "equipment",
      columns: [
        { header: "器材コード", name: "code", required: true },
        { header: "名称", name: "name", required: true },
        { header: "単位", name: "unit" },
        { header: "価格", name: "price", type: "decimal", required: true },
      ],
    },
    {
      label: "病名",
      key: "diseases",
      columns: [
        { header: "傷病名コード", name: "code", required: true },
        { header: "名称", name: "name", required: true },
        { header: "ICD-10", name: "icd10Code" },
        { header: "特定疾患", name: "isSpecificDisease", type: "flag" },
      ],
    },
    {
      label: "コメント",
      key: "comments",
      columns: [
        { header: "コメントコード", name: "code", required: true },
        { header: "文章", name: "text", required: true },
        { header: "値が要る", name: "needsValue", type: "flag" },
      ],
    },
  ];

export const DPC_FILES: (FileKind & { key: Exclude<keyof DpcFilesInput, "effectiveFrom"> })[] = [
  {
    label: "分類",
    key: "classifications",
    columns: [
      { header: "分類番号", name: "code", required: true },
      { header: "傷病名", name: "diseaseName", required: true },
      { header: "入院日Ⅰ", name: "day1", type: "number", required: true },
      { header: "入院日Ⅱ", name: "day2", type: "number", required: true },
      { header: "入院日Ⅲ", name: "day3", type: "number", required: true },
      { header: "点数Ⅰ", name: "points1", type: "number", required: true },
      { header: "点数Ⅱ", name: "points2", type: "number", required: true },
      { header: "点数Ⅲ", name: "points3", type: "number", required: true },
    ],
  },
  {
    label: "定義表",
    key: "definitions",
    columns: [
      { header: "分類番号", name: "classificationCode" },
      { header: "疾病の 6 桁", name: "majorCode", required: true },
      {
        header: "種類",
        name: "kind",
        options: ["ICD", "手術", "手術・処置等１", "手術・処置等２", "定義副傷病", "重症度等"],
        required: true,
      },
      { header: "コード", name: "code", required: true },
      { header: "名称", name: "name", required: true },
      { header: "分岐", name: "branchFlag", required: true },
    ],
  },
  {
    label: "コーディングの点検",
    key: "codingChecks",
    columns: [
      {
        header: "種類",
        name: "kind",
        options: ["原則使用不可", "詳細不明", "疑いの確認", "手術との不一致", "処置との不一致", "根拠の値が必要"],
        required: true,
      },
      { header: "ICD-10", name: "icdPattern", required: true },
      { header: "知らせる文章", name: "message", required: true },
      { header: "重さ", name: "severity", options: ["不可", "警告"], required: true },
    ],
  },
];

const FLAGS = ["はい", "1", "true", "○"];

/** ファイルを、バックエンドに渡す行にする。読めない行は、理由を付けて返す */
export function readRows(csv: string, columns: Column[]) {
  const [header = [], ...lines] = parseCsv(csv.replace(/^\uFEFF/, ""));
  const missing = columns.filter(({ header: name, required }) => required && !header.includes(name));
  const rows: Record<string, unknown>[] = [];
  const problems: string[] = [];
  if (missing.length > 0) {
    problems.push(`見出しがありません：${missing.map(({ header: name }) => name).join("、")}`);
    return { rows, problems };
  }
  lines.forEach((cells, index) => {
    const row: Record<string, unknown> = {};
    for (const { header: label, name, type, options, required } of columns) {
      const cell = cells[header.indexOf(label)]?.trim() ?? "";
      const isWrong =
        (cell === "" && required) ||
        (cell !== "" && options && !options.includes(cell)) ||
        (cell !== "" && (type === "number" || type === "decimal") && Number.isNaN(Number(cell)));
      if (isWrong) problems.push(`${index + 2} 行目：「${label}」${cell ? `の「${cell}」は使えません` : "が空です"}`);
      if (cell !== "") row[name] = type === "number" ? Number(cell) : type === "flag" ? FLAGS.includes(cell) : cell;
    }
    rows.push(row);
  });
  return { rows, problems };
}

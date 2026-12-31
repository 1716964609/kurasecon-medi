import type {
  AccidentFeeItem,
  ColumnException,
  LiabilityStandard,
  StatementColumn,
  StatementLine,
  StatementRates,
  StatementTotals,
} from "@/features/accidents/types";
import type { CalculationUnit } from "./types";

// 自賠責の計算（BR-321～324）。本物はバックエンドが行う。ここは、画面を動かすための簡単な写しである。
// 小数の誤差を出さないように、金額は 1/1000 円の整数で計算する。

export type AccidentMasters = {
  accidentFeeItems: AccidentFeeItem[];
  liabilityStandards: LiabilityStandard[];
  columnExceptions: ColumnException[];
};

const isActive = (item: { startDate: string; endDate?: string }, on: string) =>
  item.startDate <= on && (!item.endDate || item.endDate >= on);

export const standardOn = ({ liabilityStandards }: AccidentMasters, on: string) =>
  liabilityStandards.find((s) => isActive(s, on)) ?? liabilityStandards[0];

/** A～D と合計。端数は、合計で 1 回だけ四捨五入する（BR-323） */
export function statementTotals(lines: StatementLine[], rates: StatementRates): StatementTotals {
  const pointsOf = (column: StatementColumn) =>
    lines.filter((l) => l.column === column).reduce((sum, l) => sum + (l.points ?? 0) * l.count, 0);
  const amountOf = (columns: StatementLine["column"][]) =>
    lines.filter((l) => columns.includes(l.column)).reduce((sum, l) => sum + (l.amount ?? 0) * l.count, 0);
  const technicalPoints = pointsOf("技術");
  const medicinePoints = pointsOf("薬剤等");
  const examinationAmount = amountOf(["診察"]);
  const percent = 100 + rates.ratePercent;
  const technical = technicalPoints * Math.round(rates.technicalPrice * 10) * percent;
  const medicine = medicinePoints * Math.round(rates.medicinePrice * 10) * 100;
  const examination = examinationAmount * percent * 10;
  const other = Math.round(amountOf(["その他", "食事", "文書料"]) * 1000);
  return {
    technicalPoints,
    medicinePoints,
    examinationAmount,
    technical,
    medicine,
    examination,
    other,
    total: Math.round((technical + medicine + examination + other) / 1000),
  };
}

/** 見本の診療行為には区分番号がないので、名前から決める */
const SECTION_CODES: Record<string, string> = { 初診料: "A000", 再診料: "A001", 食事の標準負担額: "食事" };
/** 四肢と手の倍率（BR-214）。処置、手術、リハビリだけに掛け、1 点未満は切り上げる */
const SITE_RATES = { 四肢: 15, 手: 20 } as const;
export const hasSiteRate = (code: string) => /^[458]/.test(code);
/** 薬。フィルムと材料は、見本の項目にない */
const isMedicine = (code: string) => /^2/.test(code);

/** 自賠責の基準での 1 行。健康保険の項目は、労災と自賠責だけの項目に置き換える（BR-302） */
export function accidentLine(
  unit: Pick<CalculationUnit, "code" | "name" | "note" | "points" | "count" | "column" | "site">,
  masters: AccidentMasters,
  on: string,
): StatementLine {
  const { ratePercent } = standardOn(masters, on);
  const base = { code: unit.code, name: unit.name, count: unit.count, remark: unit.note };
  const item = masters.accidentFeeItems.find(
    (i) => i.replaces === SECTION_CODES[unit.name] && i.replaces && i.appliesTo !== "労災" && isActive(i, on),
  );
  if (item?.valueType === "金額") {
    const column = unit.column ?? item.column ?? "その他";
    // 食事と室料は、ここで加算率を掛けておく。診察は、計算欄で掛ける（BR-324）
    const hasOwnRate = item.usesRate && column !== "診察";
    return {
      ...base,
      name: item.name,
      column,
      amount: hasOwnRate ? (item.value * (100 + ratePercent)) / 100 : item.value,
      remark: hasOwnRate && ratePercent > 0 ? `${item.value}円 × ${(100 + ratePercent) / 100}` : unit.note,
    };
  }
  const points = item?.value ?? unit.points;
  const exception = masters.columnExceptions.find((e) => e.name === unit.name)?.column;
  const site = hasSiteRate(unit.code) ? unit.site : undefined;
  return {
    ...base,
    name: item?.name ?? unit.name,
    column: unit.column ?? exception ?? (isMedicine(unit.code) ? "薬剤等" : "技術"),
    points: site ? Math.ceil((points * SITE_RATES[site]) / 10) : points,
    remark: site ? `${site}　${points}点 × ${SITE_RATES[site] / 10}` : unit.note,
  };
}

/** 健康保険で計算した事故の分。1 点 10 円とし、加算率は使わない（BR-354） */
export const HEALTH_INSURANCE_RATES: StatementRates = { technicalPrice: 10, medicinePrice: 10, ratePercent: 0 };
export const healthInsuranceLine = (unit: CalculationUnit): StatementLine => ({
  code: unit.code,
  name: unit.name,
  column: isMedicine(unit.code) ? "薬剤等" : "技術",
  points: unit.points,
  count: unit.count,
  remark: unit.note,
});

/** 公式の記入例と、補足文書の検算例（NFR-047）。点数は、2 番目から後が架空 */
const line = (column: StatementLine["column"], values: Partial<StatementLine>): StatementLine => ({
  code: "",
  column,
  name: column,
  count: 1,
  ...values,
});
const STANDARD_RATES: StatementRates = { technicalPrice: 12, medicinePrice: 12, ratePercent: 20 };
export const CALCULATION_EXAMPLES: {
  id: string;
  name: string;
  lines: StatementLine[];
  rates: StatementRates;
  expected: number;
}[] = [
  {
    id: "1",
    name: "東京都医師会の手引きの記入例",
    lines: [
      line("技術", { points: 15519 }),
      line("薬剤等", { points: 148 }),
      line("診察", { amount: 10120 }),
      line("その他", { amount: 21088 }),
    ],
    rates: STANDARD_RATES,
    expected: 258_482,
  },
  {
    id: "2",
    name: "外来の再診。外来管理加算と薬剤あり",
    lines: [line("技術", { points: 52 }), line("薬剤等", { points: 30 }), line("診察", { amount: 1430 + 920 })],
    rates: STANDARD_RATES,
    expected: 3929,
  },
  {
    id: "3",
    name: "四肢の処置。101 点 × 1.5",
    lines: [line("技術", { points: 152 }), line("診察", { amount: 1430 })],
    rates: STANDARD_RATES,
    expected: 3905,
  },
  {
    id: "4",
    name: "入院 10 日。食事 27 食、文書料あり",
    lines: [
      line("技術", { points: 1300, count: 10 }),
      line("食事", { amount: 1056, count: 27 }),
      line("その他", { amount: 2000 }),
      line("文書料", { amount: 8000 }),
    ],
    rates: STANDARD_RATES,
    expected: 225_712,
  },
  {
    id: "5",
    name: "端数の処理。非課税の医療機関",
    lines: [line("技術", { points: 331 }), line("薬剤等", { points: 77 })],
    rates: { technicalPrice: 11.5, medicinePrice: 11.5, ratePercent: 20 },
    expected: 5453,
  },
];

/** 欄の例外を登録できる、見本の診療行為 */
export const SAMPLE_COLUMN_NAMES = [
  "創傷処置",
  "単純撮影",
  "静脈内注射",
  "点滴注射",
  "運動器リハ（Ⅰ）",
  "腰部、胸部又は頸部固定帯加算",
];

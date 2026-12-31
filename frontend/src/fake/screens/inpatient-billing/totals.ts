import type { FakeData } from "@/fake/data";
import { SELF_PAY } from "@/fake/screens/patient/combinations";
import { accidentLine } from "@/fake/accident-costs";
import type { CostCalendar, CostRow, Invoice, Patient } from "@/fake/types";
import { daysBetween } from "@/lib/format";
import { pointsOfShares, sharesOf, totalBurden, type PointLine } from "@/fake/screens/billing/insurance-burden";

const isLiability = (row: CostRow) => row.insurance?.startsWith("自賠責") ?? false;

/** 患者に請求しない行。包括されたものと、算定しないもの（BR-184） */
export function isBundled(row: CostRow) {
  // 自賠責の分は、出来高で計算する（BR-329）
  if (row.bundling === "自動") return row.bundledInto !== undefined && !(row.bundledInto === "DPC" && isLiability(row));
  return row.bundling !== "常に出来高";
}

export const countOf = (row: CostRow) => Object.values(row.counts).reduce((sum, count) => sum + count, 0);

/** 点数で計算する行。自賠責では食事も保険会社に請求するので、一緒に入れる */
export function linesOfCalendar({ rows, month }: CostCalendar, admittedOn: string): PointLine[] {
  return rows
    .filter((row) => !isBundled(row) && (row.unit === "点" || (row.code === "97" && isLiability(row))))
    .flatMap((row) => {
      const line = { ...row, points: row.unitPrice, count: countOf(row) };
      if (row.code !== "90" || !isLiability(row)) return line;
      // 入院基本料は、入院から 2 週間以内が 1.3 倍、その後が 1.01 倍（BR-214）
      const early = Object.entries(row.counts)
        .filter(([day]) => daysBetween(admittedOn, `${month}-${day.padStart(2, "0")}`) < 14)
        .reduce((sum, [, count]) => sum + count, 0);
      return (
        [
          [early, 1.3, "2 週間以内"],
          [line.count - early, 1.01, "2 週間を超えた日"],
        ] as const
      )
        .filter(([count]) => count > 0)
        .map(([count, rate, note]) => ({
          ...line,
          points: Math.round(row.unitPrice * rate),
          count,
          note: `${row.unitPrice}点 × ${rate}（${note}）`,
        }));
    });
}

const admissionOf = (data: FakeData, calendar: CostCalendar) =>
  data.hospitalizations.find((h) => h.id === calendar.hospitalizationId)?.admittedOn ?? `${calendar.month}-01`;

/** 1 行の計。自賠責の分は、労災の基準に置き換えた値で出す */
export function rowTotal(data: FakeData, calendar: CostCalendar, row: CostRow) {
  if (!isLiability(row)) return { value: row.unitPrice * countOf(row), isYen: row.unit === "円" };
  const lines = linesOfCalendar({ ...calendar, rows: [row] }, admissionOf(data, calendar)).map((line) =>
    accidentLine(line, data, calendar.syncedUntil),
  );
  return {
    value: lines.reduce((sum, line) => sum + (line.amount ?? line.points ?? 0) * line.count, 0),
    isYen: lines.some((line) => line.amount !== undefined),
  };
}

const DPC_PROBLEM = "DPC の分類が";
/** まだ残っている問題。全部を自賠責で払うなら、DPC では計算しないので分類は要らない（BR-329） */
export function openProblemsOf({ problems, rows }: CostCalendar) {
  const isAllLiability = rows.length > 0 && rows.filter((row) => row.unit === "点").every(isLiability);
  return problems.filter((p) => !p.isResolved && !(isAllLiability && p.message.startsWith(DPC_PROBLEM)));
}

/** 高額療養費の区分ウ（BR-192）。ほかの区分は見本に入れていない */
function ceilingOf(medicalFee: number, isFrequent: boolean) {
  if (isFrequent) return 44_400;
  return 85_800 + Math.max(0, Math.round((medicalFee - 286_000) * 0.01));
}

/** 1 か月の点数と自己負担の概算（UC-066 の手順 4） */
export function calculateTotals(data: FakeData, calendar: CostCalendar, patient: Patient) {
  const charged = calendar.rows.filter((row) => !isBundled(row));
  const sum = (rows: CostRow[]) => rows.reduce((total, row) => total + row.unitPrice * countOf(row), 0);
  const shares = sharesOf(data, patient, linesOfCalendar(calendar, admissionOf(data, calendar)), calendar.syncedUntil);
  const { insured: burden, selfPay } = totalBurden(shares);
  const points = pointsOfShares(shares);
  const meals = sum(charged.filter((row) => row.code === "97" && !isLiability(row)));
  // 同意書のない差額は請求できない（UC-057）
  const services = sum(
    charged.filter(
      (row) =>
        row.unit === "円" &&
        row.code !== "97" &&
        data.consents.some((c) => c.patientId === patient.id && c.serviceName === row.name && !c.revokedOn),
    ),
  );
  const limit = data.profileEntries.find(
    (e) =>
      e.patientId === patient.id &&
      e.kind === "限度額" &&
      e.values.category === "区分ウ" &&
      e.values.startDate.slice(0, 7) <= calendar.month,
  );
  const insuredPoints = shares
    .filter((share) => share.burden > 0 && share.name !== SELF_PAY)
    .reduce((total, share) => total + share.points, 0);
  const ceiling = limit && ceilingOf(insuredPoints * 10, limit.values.isFrequent === "はい");
  const isCapped = ceiling !== undefined && ceiling < burden;
  const uninsured = services + selfPay;
  return {
    shares,
    points,
    meals,
    uninsured,
    insured: isCapped ? ceiling : burden,
    isCapped,
    total: (isCapped ? ceiling : burden) + meals + uninsured,
  };
}

export type InvoiceState = "請求未作成" | "退院時請求対象" | "定期請求対象" | "請求作成済み" | "請求作成後変更あり";
export const INVOICE_STATES: InvoiceState[] = [
  "請求未作成",
  "退院時請求対象",
  "定期請求対象",
  "請求作成済み",
  "請求作成後変更あり",
];

/** 請求の状態。「請求未作成」は、まだ月の途中のもの（UC-066 の手順 2） */
export function invoiceState(data: FakeData, calendar: CostCalendar, invoice: Invoice | undefined): InvoiceState {
  if (invoice) return invoice.status === "請求後変更" ? "請求作成後変更あり" : "請求作成済み";
  const stay = data.hospitalizations.find((h) => h.id === calendar.hospitalizationId)!;
  if (stay.dischargedOn?.startsWith(calendar.month)) return "退院時請求対象";
  return calendar.month < data.now.slice(0, 7) ? "定期請求対象" : "請求未作成";
}

import type { PaymentMethod, StatementLine, StatementTotals } from "@/features/accidents/types";
import { accidentLine, standardOn, statementTotals } from "@/fake/accident-costs";
import type { FakeData } from "@/fake/data";
import type { CalculationUnit, Patient } from "@/fake/types";
import { accidentOf, insurerNameOf, routeOn } from "@/fake/screens/accidents/combination";
import { combinationsOf, SELF_PAY } from "@/fake/screens/patient/combinations";
import { roundToTenYen } from "@/lib/money";

/** 点数のある 1 行。外来の算定単位と、コストカレンダーの行の両方を、この形で計算する */
export type PointLine = Pick<
  CalculationUnit,
  "code" | "points" | "count" | "insurance" | "name" | "column" | "site"
> & {
  note?: string;
};

export type InsuranceShare = {
  name: string;
  points: number;
  burden: number;
  sections: [label: string, points: number][];
  /** 事故の分だけが持つ */
  accident?: {
    id: string;
    method: PaymentMethod;
    /** 患者に代わって払う保険会社 */
    payer?: string;
    /** 自賠責の基準で計算したとき */
    lines?: StatementLine[];
    totals?: StatementTotals;
  };
};

/** 公費の負担割合。残りは公費が払う（BR-154） */
const SUBSIDY_RATES: Record<string, number> = { "12": 0, "21": 0.1, "54": 0.2, "80": 0 };

/** 領収証の区分。診療識別の範囲で分ける */
const SECTIONS: [label: string, from: number, to: number][] = [
  ["初・再診料", 11, 12],
  ["医学管理等", 13, 13],
  ["在宅医療", 14, 14],
  ["投薬", 21, 28],
  ["注射", 31, 39],
  ["処置", 40, 49],
  ["手術・麻酔", 50, 59],
  ["検査", 60, 69],
  ["画像診断", 70, 79],
  ["リハビリ・その他", 80, 89],
  ["入院料等", 90, 96],
];

/** ふだん使う組合せ。費用をすべて持つ公費があれば、それを初めに選ぶ */
function usualInsurance(data: FakeData, patient: Patient, on: string) {
  const combinations = combinationsOf(data, patient, on);
  const full = combinations.find((c) => c.subsidy && SUBSIDY_RATES[c.subsidy.values.subsidy.slice(0, 2)] === 0);
  return (full ?? combinations.find((c) => !c.subsidy)!).name;
}

/** 保険の組合せごとに、点数と自己負担を分ける（UC-058 の A1、UC-059 の手順 2） */
export function sharesOf(data: FakeData, patient: Patient, lines: PointLine[], on: string): InsuranceShare[] {
  const usual = usualInsurance(data, patient, on);
  const combinations = combinationsOf(data, patient, on);
  const names = [...new Set(lines.map((line) => line.insurance ?? usual))].sort(
    (a, b) => Number(b === usual) - Number(a === usual),
  );
  return names.map((name) => {
    const own = lines.filter((line) => (line.insurance ?? usual) === name);
    const sum = (target: PointLine[]) => target.reduce((total, line) => total + line.points * line.count, 0);
    const points = sum(own);
    const { subsidy } = combinations.find((c) => c.name === name) ?? {};
    const accident = accidentShare(data, patient, name, own, on);
    if (accident) return { name, sections: [], points, ...accident };
    return {
      name,
      points,
      burden: burdenOf(points, name, patient, subsidy?.values),
      sections: SECTIONS.map(([label, from, to]): [string, number] => [
        label,
        sum(own.filter((line) => Number(line.code) >= from && Number(line.code) <= to)),
      ]).filter(([, value]) => value > 0),
    };
  });
}

/** 事故の分の、診療費と患者の負担（BR-325） */
function accidentShare(data: FakeData, patient: Patient, name: string, lines: PointLine[], on: string) {
  const found = accidentOf(data, patient.id, name);
  if (!found) return undefined;
  const route = routeOn(data, found.accident.id, on);
  const method = route?.method ?? "確認中";
  const payer = insurerNameOf(data, route?.accidentInsurerId);
  if (!found.isLiability) {
    const points = lines.reduce((total, line) => total + line.points * line.count, 0);
    const isPaid = route?.copaymentPayer === "保険会社";
    return {
      burden: isPaid ? 0 : burdenOf(points, name, patient),
      accident: { id: found.accident.id, method, payer: isPaid ? payer : undefined },
    };
  }
  const converted = lines.map((line) => accidentLine(line, data, on));
  const totals = statementTotals(converted, standardOn(data, on));
  return {
    points: totals.technicalPoints + totals.medicinePoints,
    burden: method === "窓口で全額" ? totals.total : 0,
    accident: { id: found.accident.id, method, payer, lines: converted, totals },
  };
}

function burdenOf(points: number, name: string, patient: Patient, subsidy?: Record<string, string>) {
  // 労災は、労災保険がすべて払う
  if (name.startsWith("労災")) return 0;
  // 自費は、見本では 1 点を 10 円にする
  if (name === SELF_PAY) return points * 10;
  const { burdenRate } = patient.insurance;
  // 10 円単位に四捨五入する（BR-167）
  if (!subsidy) return roundToTenYen(points * burdenRate);
  const rate = Math.min(burdenRate, (SUBSIDY_RATES[subsidy.subsidy.slice(0, 2)] ?? burdenRate) * 10);
  return Math.min(roundToTenYen(points * rate), subsidy.limit ? Number(subsidy.limit) : Infinity);
}

/** 合計点数。自賠責で金額に置き換わる初診料などは、点数に入れない */
export const pointsOfShares = (shares: InsuranceShare[]) => shares.reduce((sum, share) => sum + share.points, 0);

/** 自己負担を、保険診療と自費に分ける */
export function totalBurden(shares: InsuranceShare[]) {
  const sum = (isSelfPay: boolean) =>
    shares.filter((share) => (share.name === SELF_PAY) === isSelfPay).reduce((total, share) => total + share.burden, 0);
  return { insured: sum(false), selfPay: sum(true) };
}

/** 選べる組合せの名前。先頭が、ふだん使うもの */
export function insuranceNames(data: FakeData, patient: Patient, on: string) {
  const usual = usualInsurance(data, patient, on);
  return [usual, ...combinationsOf(data, patient, on).flatMap(({ name }) => (name === usual ? [] : name))];
}

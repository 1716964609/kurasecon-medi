import { orderCosts, type CostMasters } from "./order-costs";
import type {
  AccountingProblem,
  CalculationUnit,
  Medicine,
  Order,
  Prescription,
  Rp,
  SessionAccounting,
  SpecialCharge,
} from "./types";
import { medicinePoints, roundSpecialCharge } from "@/lib/money";

// 本物の計算はレセコンのバックエンドが行う。ここは、画面を動かすための簡単な写しである。
// 薬の計算の仕方は BR-160～162 に合わせ、点数と薬価は見本を使う。照射と輸血は order-costs.ts で求める。

/** 見本の点数。本物の点数表ではない */
export const SAMPLE_PROCEDURES: Omit<CalculationUnit, "id" | "count" | "isAuto">[] = [
  { code: "11", name: "初診料", points: 300 },
  { code: "12", name: "再診料", points: 80 },
  { code: "13", name: "特定疾患療養管理料", points: 100 },
  { code: "31", name: "皮下、筋肉内注射", points: 30 },
  { code: "32", name: "静脈内注射", points: 40 },
  { code: "33", name: "点滴注射", points: 60 },
  { code: "40", name: "創傷処置", points: 50 },
  { code: "60", name: "末梢血液一般検査", points: 20 },
  { code: "60", name: "静脈採血料", points: 40 },
  { code: "60", name: "心電図", points: 130 },
  { code: "60", name: "心エコー", points: 200 },
  { code: "60", name: "腹部エコー", points: 200 },
  { code: "60", name: "肺機能", points: 100 },
  { code: "80", name: "処方箋料", points: 60 },
];

const quarter = (medicine: Medicine) => medicine.price / 4;

function medicationUnit(rp: Rp, isDispensedHere: boolean): Omit<CalculationUnit, "id"> | null {
  if (!isDispensedHere) return null;
  const isExternal = rp.items[0].medicine.dosageForm === "外用";
  const yen = rp.items.reduce(
    (sum, { medicine, dose, otcJudgement }) =>
      sum + (otcJudgement?.result === "○" ? medicine.price - quarter(medicine) : medicine.price) * dose,
    0,
  );
  return {
    code: isExternal ? "23" : rp.usage?.isAsNeeded ? "22" : "21",
    name: rp.items.map((item) => item.medicine.name).join("、"),
    note: rp.usage?.name,
    points: medicinePoints(yen),
    count: rp.days ?? rp.repeatCount ?? 1,
    isAuto: true,
  };
}

/** 項目が一つだけのオーダーから、算定する診療行為を選ぶ */
function procedureOf(order: Order): { name: string; count: number; note?: string } | null {
  if (order.kind === "生体検査") return { name: order.values.item, count: 1 };
  if (order.kind === "注射") {
    const { technique, medicine, times } = order.values;
    const name = technique === "点滴注射" || technique === "静脈内注射" ? technique : "皮下、筋肉内注射";
    return { name, count: times.split("、").length, note: medicine };
  }
  if (order.kind === "会計依頼" && SAMPLE_PROCEDURES.some((p) => p.name === order.values.item))
    return { name: order.values.item, count: Number(order.values.quantity) };
  return null;
}

/** 診療録と、照射と輸血のほかのオーダーから、算定する項目を作る（UC-058 の手順 2） */
function basicUnits(orders: Order[]): Omit<CalculationUnit, "id">[] {
  const find = (name: string) => SAMPLE_PROCEDURES.find((p) => p.name === name)!;
  const units: Omit<CalculationUnit, "id">[] = [{ ...find("再診料"), count: 1, isAuto: true }];
  for (const order of orders) {
    if (order.kind === "処方") {
      for (const rp of order.rps) {
        const unit = medicationUnit(rp, order.dispensing === "院内");
        if (unit) units.push(unit);
      }
      if (order.dispensing === "院外") units.push({ ...find("処方箋料"), count: 1, isAuto: true });
    }
    if (order.kind === "検体検査") {
      for (const test of order.tests) units.push({ code: "60", name: test, points: 20, count: 1, isAuto: true });
      units.push({ ...find("静脈採血料"), count: 1, isAuto: true });
    }
    const procedure = procedureOf(order);
    if (procedure) units.push({ ...find(procedure.name), count: procedure.count, note: procedure.note, isAuto: true });
  }
  return units;
}

/** 照射と輸血の費用を、会計の項目と問題にする。others は、同じ患者のほかのオーダー */
export function orderAccounting(orders: Order[], others: Order[], masters: CostMasters) {
  const { units, problems } = orderCosts(orders, others, masters);
  return {
    units: units.map(({ code, name, note, points }) => ({ code, name, note, points, count: 1, isAuto: true })),
    problems: problems.map(({ orderId, severity, message }, index): AccountingProblem => ({
      id: `order-${orderId}-${index + 1}`,
      severity,
      message,
      isResolved: false,
    })),
  };
}

/** allOrders には、月ごとの回数を数えるために、すべてのオーダーを渡す */
export function createAccounting(sessionId: string, allOrders: Order[], masters: CostMasters): SessionAccounting {
  const orders = allOrders.filter((o) => o.sessionId === sessionId);
  const others = allOrders.filter((o) => o.sessionId !== sessionId && o.patientId === orders[0]?.patientId);
  const { units, problems } = orderAccounting(orders, others, masters);
  return {
    id: `a${sessionId}`,
    sessionId,
    status: "未確定",
    units: [...basicUnits(orders), ...units]
      .map((unit, index) => ({ ...unit, id: `auto-${index + 1}` }))
      .sort((a, b) => a.code.localeCompare(b.code)),
    problems,
    conflicts: [],
    revisions: [],
  };
}

/** 院内で渡す薬の特別の料金。院外のときは薬局が徴収する（UC-060 の A1） */
export function specialCharges(orders: Order[]): SpecialCharge[] {
  return orders
    .filter((order): order is Order & Prescription => order.kind === "処方" && order.dispensing === "院内")
    .map((order) =>
      order.rps
        .flatMap((rp) => rp.items.map((item) => ({ item, times: rp.days ?? rp.repeatCount ?? 1 })))
        .filter(({ item }) => item.otcJudgement?.result === "○")
        .reduce((sum, { item, times }) => sum + quarter(item.medicine) * item.dose * times, 0),
    )
    .filter((yen) => yen > 0)
    .map((yen) => ({ kind: "一部保険外療養", amount: roundSpecialCharge(yen), tax: 0 }));
}

import type { Accident, AccidentCertificate, PaymentRoute, Statement, StatementLine } from "@/features/accidents/types";
import {
  accidentLine,
  HEALTH_INSURANCE_RATES,
  healthInsuranceLine,
  standardOn,
  statementTotals,
} from "@/fake/accident-costs";
import type { FakeData } from "@/fake/data";
import type { CalculationUnit, Patient } from "@/fake/types";
import { sharesOf } from "@/fake/screens/billing/insurance-burden";
import { linesOfCalendar } from "@/fake/screens/inpatient-billing/totals";
import { daysIn } from "@/fake/cost-calendar";
import { addMonths, daysBetween } from "@/lib/format";
import { combinationNameOf, routesOf } from "./combination";

/** 明細書の一枚分。まだ作っていないものも、同じ形で見せる（BR-335） */
export type StatementDraft = {
  key: string;
  accident: Accident;
  patient: Patient;
  route: PaymentRoute;
  scope: Statement["scope"];
  month: string;
  periodStart: string;
  periodEnd: string;
  actualDays: number;
  lines: StatementLine[];
  /** 健康保険で計算したときの、患者の一部負担金 */
  copayment?: number;
  certificate?: AccidentCertificate;
  /** そろっていないもの（UC-084 の A1） */
  missing: string[];
  /** 診療月が終わっていない */
  isOngoing: boolean;
};

const lastDayOf = (month: string) => `${month}-${String(daysIn(month)).padStart(2, "0")}`;
const later = (a: string, b: string) => (a > b ? a : b);
const earlier = (a: string, b: string | undefined) => (b && b < a ? b : a);

/** 保険会社に文書を渡してよいか（BR-319、BR-340） */
export const hasConsent = (
  data: FakeData,
  accidentInsurerId: string | undefined,
  items: readonly string[],
  on: string,
) =>
  data.disclosureConsents.some(
    (c) =>
      c.accidentInsurerId === accidentInsurerId &&
      (!c.revokedOn || c.revokedOn > on) &&
      items.every((item) => c.items.some((i) => i === item)),
  );

export const certificateFor = (data: FakeData, accidentId: string, from: string, to: string) =>
  data.accidentCertificates.find(
    (c) => c.accidentId === accidentId && c.status !== "差し替え済" && c.periodStart <= to && c.periodEnd >= from,
  );

/** 事故の分の会計を、支払方法の期間、診療月、入外ごとにまとめる */
export function draftsOf(data: FakeData, accident: Accident): StatementDraft[] {
  const today = data.now.slice(0, 10);
  const patient = data.patients.find((p) => p.id === accident.patientId)!;
  return routesOf(data, accident.id)
    .filter((route) => route.method !== "確認中" && route.method !== "労災")
    .flatMap((route) => {
      const name = combinationNameOf(patient, accident, route);
      const isIn = (date: string) => date >= route.startDate && (!route.endDate || date <= route.endDate);
      const isHealthInsurance = route.method === "健康保険";
      const convert = (unit: CalculationUnit, on: string) =>
        isHealthInsurance ? healthInsuranceLine(unit) : accidentLine(unit, data, on);

      const visits = data.accountings.flatMap((accounting) => {
        const session = data.sessions.find((s) => s.id === accounting.sessionId);
        const on = session?.scheduledAt.slice(0, 10) ?? "";
        const units = accounting.units.filter((unit) => unit.insurance === name);
        if (session?.patientId !== patient.id || !isIn(on) || units.length === 0) return [];
        const share = sharesOf(data, patient, units, on)[0];
        return [
          {
            scope: "外来" as const,
            month: on.slice(0, 7),
            days: 1,
            isFinalized: accounting.status === "確定",
            lines: units.map((unit) => convert(unit, on)),
            copayment: isHealthInsurance ? Math.round((share.points * patient.insurance.burdenRate) / 10) * 10 : 0,
          },
        ];
      });
      const stays = data.costCalendars.flatMap((calendar) => {
        const stay = data.hospitalizations.find((h) => h.id === calendar.hospitalizationId);
        if (stay?.patientId !== patient.id || calendar.month < route.startDate.slice(0, 7)) return [];
        const lines = linesOfCalendar(calendar, stay.admittedOn ?? "").filter((line) => line.insurance === name);
        if (lines.length === 0) return [];
        const last = earlier(calendar.syncedUntil, stay.dischargedOn);
        const units = lines.map((line, index): CalculationUnit => ({ ...line, id: String(index), isAuto: true }));
        return [
          {
            scope: "入院" as const,
            month: calendar.month,
            // 入院した日と退院した日を、それぞれ 1 日と数える（BR-331）
            days: daysBetween(later(`${calendar.month}-01`, stay.admittedOn ?? ""), last) + 1,
            // 入院は、確定していなくてもカレンダーの内容で作れる
            isFinalized: true,
            lines: units.map((unit) => convert(unit, calendar.syncedUntil)),
            copayment: 0,
          },
        ];
      });

      const groups = new Map<string, ((typeof visits)[number] | (typeof stays)[number])[]>();
      for (const item of [...visits, ...stays]) {
        const key = `${item.month}-${item.scope}`;
        groups.set(key, [...(groups.get(key) ?? []), item]);
      }
      return [...groups.entries()].map(([key, items]): StatementDraft => {
        const { month, scope } = items[0];
        const periodStart = later(`${month}-01`, route.startDate);
        const periodEnd = earlier(lastDayOf(month), route.endDate);
        const certificate = certificateFor(data, accident.id, periodStart, periodEnd);
        const needsCertificate = !isHealthInsurance;
        const goesToInsurer = route.method === "一括対応" || route.copaymentPayer === "保険会社";
        return {
          key: `${accident.id}-${route.id}-${key}`,
          accident,
          patient,
          route,
          scope,
          month,
          periodStart,
          periodEnd,
          actualDays: items.reduce((sum, item) => sum + item.days, 0),
          lines: mergeLines(items.flatMap((item) => item.lines)),
          copayment: isHealthInsurance ? items.reduce((sum, item) => sum + item.copayment, 0) : undefined,
          certificate: certificate?.status === "確定" ? certificate : undefined,
          missing: [
            ...(items.every((item) => item.isFinalized) ? [] : ["会計が未確定"]),
            ...(needsCertificate && certificate?.status !== "確定"
              ? [certificate ? "診断書が下書き" : "診断書がない"]
              : []),
            ...(goesToInsurer &&
            !hasConsent(
              data,
              route.accidentInsurerId,
              isHealthInsurance ? ["診療報酬明細書"] : ["診断書", "診療報酬明細書"],
              today,
            )
              ? ["同意書がない"]
              : []),
          ],
          isOngoing: month >= today.slice(0, 7) && accident.status === "治療中" && !route.endDate,
        };
      });
    })
    .sort((a, b) => a.periodStart.localeCompare(b.periodStart));
}

/** 同じ項目をまとめて、回数にする */
function mergeLines(lines: StatementLine[]) {
  const merged = new Map<string, StatementLine>();
  for (const line of lines) {
    const key = [line.code, line.name, line.column, line.points, line.amount, line.remark].join("|");
    const same = merged.get(key);
    merged.set(key, same ? { ...same, count: same.count + line.count } : line);
  }
  return [...merged.values()].sort((a, b) => a.code.localeCompare(b.code));
}

export const isLive = (statement: Statement) => statement.status !== "取消済";
const isSameSheet = (statement: Statement, draft: StatementDraft) =>
  isLive(statement) &&
  statement.routeId === draft.route.id &&
  statement.scope === draft.scope &&
  statement.periodStart <= draft.periodEnd &&
  statement.periodEnd >= draft.periodStart;

export const statementOf = (data: FakeData, draft: StatementDraft) =>
  data.statements.find((s) => isSameSheet(s, draft));

/** まだ明細書を作っていないもの */
export const pendingDrafts = (data: FakeData, accident: Accident) =>
  draftsOf(data, accident).filter((draft) => !statementOf(data, draft));

/** 文書料。明細書を作り直したときは、もう一度は加えない（BR-338） */
function documentLines(data: FakeData, draft: StatementDraft): StatementLine[] {
  const { certificateFee, statementFee } = standardOn(data, draft.periodEnd);
  const names = draft.route.method === "健康保険" ? [statementFee] : [certificateFee, statementFee];
  return names.map((name) => ({
    code: "",
    column: "文書料",
    name,
    amount: data.nonInsuredServices.find((s) => s.name === name)?.amount ?? 0,
    count: 1,
  }));
}

/** mandatedTo は、患者が受け取りを病院に任せたときの、相手の自賠責の会社（UC-086 の A3） */
export function buildStatement(
  data: FakeData,
  draft: StatementDraft,
  mandatedTo?: string,
): Omit<Statement, "id" | "version" | "status"> {
  const { route } = draft;
  const isHealthInsurance = route.method === "健康保険";
  const lines = [...draft.lines, ...documentLines(data, draft)];
  const rates = isHealthInsurance ? HEALTH_INSURANCE_RATES : standardOn(data, draft.periodEnd);
  const totals = statementTotals(lines, rates);
  const fees = documentLines(data, draft).reduce((sum, line) => sum + (line.amount ?? 0), 0);
  const purpose: Statement["purpose"] =
    mandatedTo !== undefined
      ? "委任による請求"
      : route.method === "一括対応"
        ? "一括対応の請求"
        : route.method === "窓口で全額"
          ? "患者に交付"
          : route.copaymentPayer === "保険会社"
            ? "一部負担金の請求"
            : "第三者行為の写し";
  return {
    accidentId: draft.accident.id,
    routeId: route.id,
    purpose,
    accidentInsurerId: mandatedTo ?? route.accidentInsurerId,
    scope: draft.scope,
    periodStart: draft.periodStart,
    periodEnd: draft.periodEnd,
    actualDays: draft.actualDays,
    certificateId: draft.certificate?.id,
    rates: {
      technicalPrice: rates.technicalPrice,
      medicinePrice: rates.medicinePrice,
      ratePercent: rates.ratePercent,
    },
    lines,
    totals,
    // 一部負担金の請求では、一部負担金と文書料だけにする（BR-353）
    billedAmount: isHealthInsurance
      ? purpose === "一部負担金の請求"
        ? (draft.copayment ?? 0) + fees
        : fees
      : totals.total,
  };
}

/** 確定した後に、会計が変わったか（UC-084 の A2） */
export function revisedDraft(data: FakeData, statement: Statement) {
  const accident = data.accidents.find((a) => a.id === statement.accidentId)!;
  const draft = draftsOf(data, accident).find((d) => isSameSheet(statement, d));
  return draft && buildStatement(data, draft).totals.total !== statement.totals.total ? draft : undefined;
}

export const paidOf = (data: FakeData, statementId: string) =>
  data.insurerPayments
    .filter((payment) => !payment.isCanceled)
    .flatMap((payment) => payment.allocations)
    .filter((allocation) => allocation.statementId === statementId)
    .reduce((sum, allocation) => sum + allocation.amount, 0);

export const isWaiting = ({ status }: Statement) => status === "送付済" || status === "一部入金";

/** 入金予定日を過ぎた日数。過ぎていなければ 0（BR-343） */
export function overdueDays(data: FakeData, statement: Statement) {
  if (!isWaiting(statement) || !statement.dueOn || statement.shortfallHandling === "応じる") return 0;
  return Math.max(0, daysBetween(statement.dueOn, data.now));
}

/** 入金予定日は、送付日の翌月末日（BR-337） */
export const dueDateOf = (sentOn: string) => lastDayOf(addMonths(`${sentOn.slice(0, 7)}-01`, 1).slice(0, 7));

/** 自院がこれまでに計算した事故の診療費（BR-328） */
export function accumulatedCost(data: FakeData, accident: Accident) {
  const drafts = draftsOf(data, accident);
  const made = data.statements.filter((s) => s.accidentId === accident.id && isLive(s));
  const costOf = (lines: StatementLine[], rates: Statement["rates"]) =>
    statementTotals(
      lines.filter((line) => line.column !== "文書料"),
      rates,
    ).total;
  return (
    made.reduce((sum, s) => sum + costOf(s.lines, s.rates), 0) +
    drafts
      .filter((draft) => !statementOf(data, draft))
      .reduce((sum, draft) => {
        const rates = draft.route.method === "健康保険" ? HEALTH_INSURANCE_RATES : standardOn(data, draft.periodEnd);
        return sum + costOf(draft.lines, rates);
      }, 0)
  );
}

/** 2 か月を過ぎた遅れは、赤で示す（UC-085 の A3） */
export const delayTone = (days: number) => (days > 60 ? ("problem" as const) : ("pending" as const));

/** 患者が自賠責に請求できる最後の日（BR-348） */
export const claimLimits = (accident: Accident) => [
  { label: "傷害", lastDay: addMonths(accident.accidentDate, 36) },
  ...(accident.status === "症状固定" && accident.endedOn
    ? [{ label: "後遺障害", lastDay: addMonths(accident.endedOn, 36) }]
    : []),
];

import type { FakeData } from "@/fake/data";
import type { CalculationUnit, Invoice } from "@/fake/types";

export function totalPoints(units: CalculationUnit[]) {
  return units.reduce((sum, unit) => sum + unit.points * unit.count, 0);
}

/** 保険診療の額の呼び名。交通事故の診療費は、保険診療の自己負担ではない（BR-325） */
export function insuredLabel(data: FakeData, invoices: Invoice[]) {
  if (invoices.every((i) => i.statementId)) return "自賠責の差額";
  const isLiability = invoices.some((i) =>
    data.accountings.some(
      (a) => a.sessionId === i.sessionId && a.units.some((unit) => unit.insurance?.startsWith("自賠責")),
    ),
  );
  return isLiability ? "保険診療と事故の診療費" : "保険診療";
}

export function invoiceTotal(invoice: Invoice) {
  const special = invoice.specialCharges.reduce((sum, charge) => sum + charge.amount + charge.tax, 0);
  return invoice.insuredAmount + invoice.mealAmount + invoice.uninsuredAmount + special - invoice.discount;
}

export function paidAmount(invoice: Invoice) {
  return invoice.payments.reduce((sum, payment) => sum + payment.amount, 0);
}

/** 残りの額。プラスは未収、マイナスは過入 */
export function balanceOf(invoice: Invoice) {
  return invoiceTotal(invoice) - paidAmount(invoice);
}

export type CollectionState = "未収" | "過入" | "領収済" | "回収しない";

export function collectionState(invoice: Invoice): CollectionState {
  if (invoice.isClosed) return "回収しない";
  const balance = balanceOf(invoice);
  return balance > 0 ? "未収" : balance < 0 ? "過入" : "領収済";
}

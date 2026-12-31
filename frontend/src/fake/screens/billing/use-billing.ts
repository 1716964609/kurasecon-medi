import { specialCharges } from "@/fake/calculate";
import { nextId, useFakeStore } from "@/fake/store";
import type { AccountingRevision, Invoice, Payment, SessionAccounting } from "@/fake/types";
import { formatShortDate } from "@/lib/format";
import { balanceOf, totalPoints } from "./amounts";
import { pointsOfShares, sharesOf, totalBurden } from "./insurance-burden";

/** 会計、請求、領収への操作。S18、S10、S21 で同じものを使う */
export function useBilling() {
  const { data, update } = useFakeStore();

  function changeInvoice(id: string, change: (invoice: Invoice) => Invoice) {
    update((d) => ({ invoices: d.invoices.map((i) => (i.id === id ? change(i) : i)) }));
  }

  function changeAccounting(id: string, change: (accounting: SessionAccounting) => SessionAccounting) {
    update((d) => ({ accountings: d.accountings.map((a) => (a.id === id ? change(a) : a)) }));
  }

  function revision(trigger: string, difference: number): AccountingRevision {
    return { at: data.now, by: data.currentStaff, trigger, difference };
  }

  /** 算定した内容を変える。確定したあとなら「要再確定」にする（UC-059 の A4） */
  function editAccounting(accounting: SessionAccounting, values: Partial<SessionAccounting>, trigger = "編集") {
    const next = { ...accounting, ...values };
    const isFinalized = accounting.status !== "未確定";
    changeAccounting(accounting.id, () => ({
      ...next,
      status: isFinalized ? "要再確定" : "未確定",
      revisions: [...accounting.revisions, revision(trigger, totalPoints(next.units) - totalPoints(accounting.units))],
    }));
    const invoice = data.invoices.find((i) => i.sessionId === accounting.sessionId);
    if (invoice && isFinalized) changeInvoice(invoice.id, (i) => ({ ...i, status: "請求後変更" }));
  }

  /** 確定して請求を作る。前に作った請求があれば、金額だけを直して領収は残す */
  function finalize(accounting: SessionAccounting) {
    const session = data.sessions.find((s) => s.id === accounting.sessionId)!;
    const patient = data.patients.find((p) => p.id === session.patientId)!;
    const shares = sharesOf(data, patient, accounting.units, session.scheduledAt.slice(0, 10));
    const points = pointsOfShares(shares);
    const burden = totalBurden(shares);
    const before = data.invoices.find((i) => i.sessionId === session.id);
    const invoice: Invoice = {
      id: nextId(data.invoices),
      patientId: patient.id,
      scope: "外来",
      label: `${formatShortDate(session.scheduledAt)} ${session.visitPurpose}`,
      sessionId: session.id,
      billedOn: data.now.slice(0, 10),
      mealAmount: 0,
      uninsuredAmount: 0,
      discount: 0,
      isClosed: false,
      payments: [],
      ...before,
      totalPoints: points,
      insuredAmount: accounting.overriddenBurden ?? burden.insured,
      ...(burden.selfPay > 0 && { uninsuredAmount: burden.selfPay }),
      specialCharges: specialCharges(data.orders.filter((o) => o.sessionId === session.id)),
      status: "確定済",
    };
    update((d) => ({
      invoices: before ? d.invoices.map((i) => (i.id === before.id ? invoice : i)) : [...d.invoices, invoice],
      sessions: d.sessions.map((s) => (s.id === session.id ? { ...s, status: "会計済" } : s)),
    }));
    changeAccounting(accounting.id, (a) => ({
      ...a,
      status: "確定",
      revisions: [...a.revisions, revision("確定して請求", points - (before?.totalPoints ?? 0))],
    }));
    return invoice.id;
  }

  /** 請求を消して未確定に戻す。領収が残っているうちは使えない（BR-170） */
  function cancelInvoice(invoice: Invoice) {
    update((d) => ({
      invoices: d.invoices.filter((i) => i.id !== invoice.id),
      sessions: d.sessions.map((s) => (s.id === invoice.sessionId ? { ...s, status: "会計待" } : s)),
      accountings: d.accountings.map((a) => (a.sessionId === invoice.sessionId ? { ...a, status: "未確定" } : a)),
    }));
  }

  function addPayment(invoice: Invoice, amount: number, method: string) {
    changeInvoice(invoice.id, (i) => ({
      ...i,
      payments: [...i.payments, { id: nextId(i.payments), method, amount, paidAt: data.now }],
    }));
  }

  /** 残りの額をまとめて領収する（BR-194） */
  function payInFull(ids: string[], method: string) {
    update((d) => ({
      invoices: d.invoices.map((i) =>
        ids.includes(i.id) && balanceOf(i) > 0
          ? {
              ...i,
              payments: [...i.payments, { id: nextId(i.payments), method, amount: balanceOf(i), paidAt: data.now }],
            }
          : i,
      ),
    }));
  }

  /** 外来はマイナスの領収を足し、入院は領収を消す（UC-061 の A5、BR-195、BR-196） */
  function cancelPayment(invoice: Invoice, payment: Payment) {
    if (invoice.scope === "入院") {
      changeInvoice(invoice.id, (i) => ({ ...i, payments: i.payments.filter((p) => p.id !== payment.id) }));
      return;
    }
    changeInvoice(invoice.id, (i) => ({
      ...i,
      payments: i.payments.map((p) => (p.id === payment.id ? { ...p, isCancelled: true } : p)),
    }));
    addPayment(invoice, -payment.amount, payment.method);
  }

  /** 期間の中の全額未収の会計を、まとめて領収済みにする（UC-062） */
  function settle(
    patientId: string,
    invoices: Invoice[],
    period: { startDate: string; endDate: string },
    method: string,
  ) {
    const settlement = {
      id: nextId(data.settlements),
      patientId,
      ...period,
      total: invoices.reduce((sum, i) => sum + balanceOf(i), 0),
      settledAt: data.now,
    };
    const ids = invoices.map((i) => i.id);
    payInFull(ids, method);
    update((d) => ({
      settlements: [...d.settlements, settlement],
      invoices: d.invoices.map((i) => (ids.includes(i.id) ? { ...i, settlementId: settlement.id } : i)),
    }));
  }

  /** 一括した分をすべて未収に戻す（BR-172） */
  function cancelSettlement(id: string) {
    update((d) => ({
      settlements: d.settlements.filter((s) => s.id !== id),
      invoices: d.invoices.map((i) => (i.settlementId === id ? { ...i, payments: [], settlementId: undefined } : i)),
    }));
  }

  return {
    changeInvoice,
    settle,
    cancelSettlement,
    editAccounting,
    finalize,
    cancelInvoice,
    addPayment,
    payInFull,
    cancelPayment,
  };
}

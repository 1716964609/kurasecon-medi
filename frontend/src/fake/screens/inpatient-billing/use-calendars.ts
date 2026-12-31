import { calculateCalendar } from "@/fake/cost-calendar";
import { nextId, useFakeStore } from "@/fake/store";
import type { AccountingRevision, CostCalendar, Invoice } from "@/fake/types";
import { formatMonth } from "@/lib/format";
import { accidentsOn, combinationNameOf } from "@/fake/screens/accidents/combination";
import { calculateTotals, countOf, openProblemsOf } from "./totals";

const pointsOf = (calendar: CostCalendar) =>
  calendar.rows.reduce((sum, row) => sum + (row.unit === "点" ? row.unitPrice * countOf(row) : 0), 0);

/** コストカレンダーへの操作（UC-065、UC-066） */
export function useCalendars() {
  const { data, update } = useFakeStore();

  function replace(id: string, next: (calendar: CostCalendar) => CostCalendar) {
    update((d) => ({ costCalendars: d.costCalendars.map((c) => (c.id === id ? next(c) : c)) }));
  }

  /** 内容を変え、誰が何のために変えたかを残す（BR-188） */
  function edit(calendar: CostCalendar, values: Partial<CostCalendar>, trigger = "編集") {
    const next = { ...calendar, ...values };
    next.rows = next.rows.toSorted((a, b) => a.code.localeCompare(b.code));
    const revision: AccountingRevision = {
      at: data.now,
      by: data.currentStaff,
      trigger,
      difference: pointsOf(next) - pointsOf(calendar),
    };
    replace(calendar.id, () => ({ ...next, revisions: [...calendar.revisions, revision] }));
    // 請求を作ったあとの変更は、請求にも印を付ける（UC-066 の A1）
    update((d) => ({
      invoices: d.invoices.map((i) =>
        i.costCalendarId === calendar.id && i.status === "確定済" ? { ...i, status: "請求後変更" } : i,
      ),
    }));
  }

  /** 指定した日までの費用を取り込む。手で足した行は残す（BR-148） */
  function sync(calendar: CostCalendar, until: string) {
    const stay = data.hospitalizations.find((h) => h.id === calendar.hospitalizationId)!;
    const { rows, problems } = calculateCalendar(stay, calendar.month, until, {
      orders: data.orders,
      masters: data,
      codings: data.dpcCodings,
    });
    const isNew = (id: string) => !calendar.problems.some((p) => p.id === id);
    edit(
      calendar,
      {
        rows: [...rows, ...calendar.rows.filter((row) => !row.isAuto)],
        syncedUntil: until,
        problems: [
          ...calendar.problems.filter(
            (p) =>
              !(p.message.startsWith("DPC の分類が") && data.dpcCodings.some((c) => c.hospitalizationId === stay.id)) &&
              // オーダーから出した問題は、取り込み直すと作り直す
              (!p.id.startsWith("order-") || problems.some((next) => next.id === p.id)),
          ),
          ...problems.filter((p) => isNew(p.id)),
        ],
      },
      "手動取り込み",
    );
  }

  /** 請求を作る。赤い問題か、未処理の変更があるものは失敗にする */
  function createInvoices(calendars: CostCalendar[]) {
    const results = calendars.map((calendar) => ({ calendar, reason: blockReason(calendar) }));
    const created = results.filter((r) => !r.reason).map((r) => r.calendar);
    update((d) => {
      let invoices: Invoice[] = d.invoices;
      for (const calendar of created) {
        const stay = d.hospitalizations.find((h) => h.id === calendar.hospitalizationId)!;
        const totals = calculateTotals(
          d,
          calendar,
          d.patients.find((p) => p.id === stay.patientId)!,
        );
        invoices = [
          ...invoices.filter((i) => i.costCalendarId !== calendar.id),
          {
            id: nextId(invoices),
            patientId: stay.patientId,
            scope: "入院",
            label: `${formatMonth(calendar.month)} 入院`,
            costCalendarId: calendar.id,
            billedOn: d.now.slice(0, 10),
            totalPoints: totals.points,
            insuredAmount: totals.insured,
            mealAmount: totals.meals,
            uninsuredAmount: totals.uninsured,
            specialCharges: [],
            discount: 0,
            status: "確定済",
            isClosed: false,
            payments: [],
          },
        ];
      }
      return { invoices };
    });
    return results.map(({ calendar, reason }) => ({ id: calendar.id, reason }));
  }

  function blockReason(calendar: CostCalendar): string | undefined {
    const invoice = data.invoices.find((i) => i.costCalendarId === calendar.id);
    if (invoice && invoice.payments.length > 0) return "領収済みなので、作り直せません。";
    if (openProblemsOf(calendar).some((p) => p.severity === "赤")) return "赤い問題が残っています。";
    const patientId = data.hospitalizations.find((h) => h.id === calendar.hospitalizationId)?.patientId;
    const patient = data.patients.find((p) => p.id === patientId)!;
    const undecided = accidentsOn(data, patient.id, calendar.syncedUntil).filter((a) => a.route.method === "確認中");
    if (
      undecided.some(({ accident, route }) =>
        calendar.rows.some((row) => row.insurance === combinationNameOf(patient, accident, route)),
      )
    )
      return "事故の支払方法が「確認中」です。";
    if (calendar.conflicts.some((c) => !c.resolution)) return "未処理のオーダーの変更があります。";
    return undefined;
  }

  function deleteInvoice(invoice: Invoice) {
    update((d) => ({ invoices: d.invoices.filter((i) => i.id !== invoice.id) }));
  }

  return { replace, edit, sync, createInvoices, blockReason, deleteInvoice };
}

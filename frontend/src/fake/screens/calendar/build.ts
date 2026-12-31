import type { FakeData } from "@/fake/data";
import type { AdministrationTask, LabTestItem, LabTestResult, Order, OrderKind, Patient, Rp } from "@/fake/types";
import { groupByCategory, resultItemsOf } from "@/fake/screens/lab-results/results";
import { summarizeOrder } from "@/fake/screens/orders/order-forms";
import { amountOf, doseLabel } from "@/fake/screens/orders/prescription";
import { addDays } from "@/lib/format";

// 患者のカレンダー（UC-075）。オーダー、投与、記録、数値から、そのつど組み立てる（BR-232）。
// 日時は「2027-03-09T10:30」の文字のまま比べる。終わりの日時は、その時刻を含まない。

export const SCALES = ["1日ごと", "8時間ごと"] as const;
export type Scale = (typeof SCALES)[number];
export type Slot = { from: string; to: string };

const dayStart = (date: string) => `${date.slice(0, 10)}T00:00`;

/** 基準日を中央に置いた 9 列（BR-225） */
export function slotsAround(baseDate: string, scale: Scale): Slot[] {
  if (scale === "1日ごと")
    return Array.from({ length: 9 }, (_, index) => {
      const date = addDays(baseDate, index - 4);
      return { from: dayStart(date), to: dayStart(addDays(date, 1)) };
    });
  return [-1, 0, 1].flatMap((offset) => {
    const date = addDays(baseDate, offset);
    return [
      { from: `${date}T00:00`, to: `${date}T08:00` },
      { from: `${date}T08:00`, to: `${date}T16:00` },
      { from: `${date}T16:00`, to: dayStart(addDays(date, 1)) },
    ];
  });
}

export const isIn = (at: string, slot: Slot) => at >= slot.from && at < slot.to;

/** 1 回ごとの印。注射は投与、ほかは行ったことだけを示す（BR-228） */
export type Mark = { id: string; at: string; status: AdministrationTask["status"]; task?: AdministrationTask };

/** 横棒 1 本。処方は Rp ごと、ほかはオーダーごとに作る */
export type Bar = {
  id: string;
  order: Order;
  rpIndex?: number;
  /** 太字で出す言葉。注射は手技、処方は用法（BR-229） */
  title?: string;
  text: string;
  from: string;
  /** 省くと、いつまでも続く */
  to?: string;
  marks: Mark[];
};

const CANCELLED = ["取消済", "取消確認済"];

export const rpText = (rp: Rp) =>
  rp.items.map((item) => `${item.medicine.name} ${doseLabel(rp)}${item.dose}${item.medicine.unit}`).join("、");

/** 日付の決まっているオーダーを、横棒にする（BR-226、BR-227、BR-231） */
export function barsOf(data: FakeData, patient: Patient): Bar[] {
  return data.orders
    .filter((o) => o.patientId === patient.id && !CANCELLED.includes(o.status))
    .sort((a, b) => (a.startDate ?? "").localeCompare(b.startDate ?? "") || Number(a.id) - Number(b.id))
    .flatMap((order) => (order.startDate ? toBars(data, order, order.startDate) : []));
}

export function undecidedOrders(data: FakeData, patient: Patient) {
  return data.orders.filter((o) => o.patientId === patient.id && !o.startDate && !CANCELLED.includes(o.status));
}

function toBars(data: FakeData, order: Order, startDate: string): Bar[] {
  const from = dayStart(startDate);
  // 中止すると、終了日が中止日の前日になる
  const end = order.endDate && dayStart(addDays(order.endDate, 1));
  const oneDay = dayStart(addDays(startDate, 1));

  if (order.kind === "処方")
    return order.rps.map((rp, rpIndex) => {
      const days = rp.days ? dayStart(addDays(startDate, rp.days)) : oneDay;
      // この Rp だけを止めたときは、止めた日の前日で終える（BR-227）
      const stopped = rp.stoppedFrom && dayStart(rp.stoppedFrom);
      const to = stopped && stopped < days ? stopped : days;
      return {
        id: `${order.id}-${rpIndex}`,
        order,
        rpIndex,
        title: [rp.usage?.name ?? rp.usageNote, amountOf(rp)].filter(Boolean).join("　"),
        text: rpText(rp),
        from,
        to: end && end < to ? end : to,
        marks: [],
      };
    });

  const bar = { id: order.id, order, text: summarizeOrder(order), from };
  switch (order.kind) {
    case "注射":
      return [
        {
          ...bar,
          title: order.values.technique,
          text: `${[order.values.times, order.values.speed].filter(Boolean).join("　")}\n${bar.text}`,
          to: end,
          marks: data.tasks
            .filter((task) => task.orderId === order.id)
            .map((task) => ({ id: task.id, at: task.scheduledAt, status: task.status, task })),
        },
      ];
    case "食事":
      return [{ ...bar, to: end, marks: [] }];
    case "リハビリ":
      return [
        {
          ...bar,
          to: end,
          marks: data.rehabilitationRecords
            .filter((r) => r.orderId === order.id && !r.isDeleted)
            .map((r) => ({ id: r.id, at: r.startedAt, status: "実施済" })),
        },
      ];
    default:
      return [
        {
          ...bar,
          title: order.kind === "検体検査" && order.isUrgent ? "至急" : undefined,
          to: oneDay,
          marks: order.isPerformed ? [{ id: order.id, at: from, status: "実施済" }] : [],
        },
      ];
  }
}

/** 列の中での場所。見えていなければ null */
export type Placed = { bar: Bar; start: number; length: number; isCutBefore: boolean; isCutAfter: boolean };

export function place(bar: Bar, slots: Slot[]): Placed | null {
  const { from, to } = bar;
  const covers = slots.map((slot) => from < slot.to && (to === undefined || to > slot.from));
  const start = covers.indexOf(true);
  if (start < 0) return null;
  return {
    bar,
    start,
    length: covers.filter(Boolean).length,
    isCutBefore: from < slots[0].from,
    isCutAfter: to === undefined || to > slots[slots.length - 1].to,
  };
}

/** 処方と注射は 1 本を 1 行にする（BR-226）。ほかは、重ならなければ同じ行に入れる */
export function toLines(kind: OrderKind, placed: Placed[]): Placed[][] {
  if (kind === "処方" || kind === "注射") return placed.map((p) => [p]);
  const lines: Placed[][] = [];
  for (const p of placed) {
    const line = lines.find((l) => l.every((q) => q.start + q.length <= p.start || p.start + p.length <= q.start));
    if (line) line.push(p);
    else lines.push([p]);
  }
  return lines.map((line) => line.sort((a, b) => a.start - b.start));
}

/** 文書記録。種類の違う元のデータを、同じ形にそろえる */
export type Entry = { id: string; type: string; at: string; by: string; content: string };

export function entriesOf(data: FakeData, patient: Patient): Entry[] {
  const outpatient = data.sessions
    .filter((s) => s.patientId === patient.id)
    .flatMap((s) => {
      const content = data.documents.find((d) => d.sessionId === s.id)?.content;
      return content ? [{ id: `外来-${s.id}`, type: "外来", at: s.scheduledAt, by: s.doctor, content }] : [];
    });
  const inpatient = data.records
    .filter((r) => r.patientId === patient.id && r.status !== "削除済")
    .map((r) => ({ id: r.id, type: r.type, at: r.at, by: r.author, content: r.content }));
  return [...outpatient, ...inpatient].sort((a, b) => a.at.localeCompare(b.at));
}

/** 検体検査の結果。1 項目を 1 行にする */
export type ResultLine = { item: LabTestItem; cells: { at: string; order: Order; result: LabTestResult }[] };

export function resultLinesOf(data: FakeData, patient: Patient): ResultLine[] {
  const cells = data.labResults.flatMap((result) => {
    const order = data.orders.find((o) => o.id === result.orderId);
    return result.patientId === patient.id && order?.startDate
      ? [{ at: dayStart(order.startDate), order, result }]
      : [];
  });
  const items = cells.flatMap(({ order }) => (order.kind === "検体検査" ? resultItemsOf(data, order) : []));
  return groupByCategory(data, items)
    .flatMap((group) => group.items)
    .map((item) => ({ item, cells: cells.filter((cell) => cell.result.item === item.name) }))
    .filter((line) => line.cells.length > 0);
}

/** 期間より前の、最も新しい日付（UC-075 の A4） */
export function latestBefore(dates: string[], slots: Slot[]) {
  return dates
    .filter((at) => at < slots[0].from)
    .sort()
    .at(-1)
    ?.slice(0, 10);
}

/** 入院何日目か。入院していない日は undefined */
export function stayDayOf(data: FakeData, patient: Patient, date: string) {
  const stay = data.hospitalizations.find(
    (h) =>
      h.patientId === patient.id &&
      h.status !== "入院予定" &&
      h.admittedOn !== undefined &&
      h.admittedOn <= date &&
      (!h.dischargedOn || date <= h.dischargedOn),
  );
  return stay && Math.round((Date.parse(date) - Date.parse(stay.admittedOn!)) / 86_400_000) + 1;
}

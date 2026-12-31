import type { Dose } from "@/features/administration/administration";
import { describeMedicines, describeRp, summarizeOrder } from "@/features/orders/order-summary";
import type { Content, OrderKind, OrderView, RpView } from "@/features/orders/order-view";
import { addDays, toLocal } from "@/lib/format";
import type { CalendarMeasurement, PatientCalendar } from "./patient-calendar";

// 日時は、日本時間の「2027-03-09T10:30」の文字のまま比べる。終わりの日時は、その時刻を含まない

export const SCALES = ["1日ごと", "8時間ごと"] as const;
export type Scale = (typeof SCALES)[number];
export type Slot = { from: string; to: string };

export const dayStart = (date: string) => `${date.slice(0, 10)}T00:00`;
export const daySlot = (date: string): Slot => ({ from: dayStart(date), to: dayStart(addDays(date, 1)) });

/** 基準日を中央に置いた 9 列（BR-225） */
export function slotsAround(baseDate: string, scale: Scale): Slot[] {
  if (scale === "1日ごと") return Array.from({ length: 9 }, (_, index) => daySlot(addDays(baseDate, index - 4)));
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
export type Mark = { id: string; at: string; status: Dose["status"]; dose?: Dose };

type CalendarRow = PatientCalendar["rows"][number];

/** 横棒 1 本。処方と注射は Rp ごと、ほかはオーダーごと（BR-226） */
export type Bar = {
  id: string;
  row: CalendarRow;
  /** 太字で出す言葉。注射は手技、処方は用法（BR-229） */
  title?: string;
  text: string;
  from: string;
  /** 省くと、いつまでも続く */
  to?: string;
  marks: Mark[];
};

export const barsOf = (calendar: PatientCalendar): Bar[] =>
  calendar.rows.map((row) => ({
    ...labelsOf(row),
    id: `${row.order.id}-${row.rp?.rp.id ?? ""}`,
    row,
    from: dayStart(row.startDate),
    to: row.isOpenEnded ? undefined : dayStart(addDays(row.endDate, 1)),
    marks: marksOf(calendar, row),
  }));

function labelsOf({ order, rp, content }: CalendarRow): Pick<Bar, "title" | "text"> {
  if (rp && order.kind === "注射") {
    const { injectionTechnique } = rp.rp;
    const conditions = describeRp({ ...rp, rp: { ...rp.rp, injectionTechnique: null } });
    return { title: injectionTechnique ?? undefined, text: `${conditions}\n${describeMedicines(rp)}` };
  }
  if (rp) return { title: describeRp(rp), text: describeMedicines(rp) };
  const isUrgent = content?.__typename === "LabTestContent" && content.tests.some(({ item }) => item.isUrgent);
  return { title: isUrgent ? "至急" : undefined, text: content ? summarizeOrder({ content }) : "" };
}

function marksOf(calendar: PatientCalendar, { order, startDate, doses }: CalendarRow): Mark[] {
  if (order.kind === "注射") {
    return doses.map((dose) => ({
      id: String(dose.task.id),
      at: `${dose.task.scheduledDate}T${dose.task.scheduledTime?.slice(0, 5) ?? "00:00"}`,
      status: dose.status,
      dose,
    }));
  }
  if (order.kind === "リハビリ") {
    return calendar.rehabilitations
      .filter(({ record }) => record.orderId === order.id && !record.isDeleted)
      .map(({ record }) => ({ id: `r${record.id}`, at: toLocal(record.startedAt), status: "実施済" }));
  }
  return calendar.receptions
    .filter(({ orderId, reception }) => orderId === order.id && reception.performedAt)
    .map(({ reception }) => {
      const at = toLocal(reception.performedAt!);
      // 予定と違う日に行ったものも、横棒の中に示す
      return { id: `d${reception.id}`, at: at.startsWith(startDate) ? at : dayStart(startDate), status: "実施済" };
    });
}

/** 一つのオーダーの行を、オーダーの一覧と同じ形に戻す */
export function contentOf(rows: CalendarRow[]): OrderView["content"] {
  const [{ order, content }] = rows;
  if (content) return content;
  const rps: RpView[] = rows.flatMap(({ rp }) => rp ?? []);
  return order.kind === "注射"
    ? ({ __typename: "Injection", rps } satisfies Content<"Injection">)
    : ({ __typename: "Prescription", rps } satisfies Content<"Prescription">);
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

/** 一度に入力した数値のまとまり */
export type MeasuredRecord = {
  id: number;
  category: string;
  at: string;
  by: string;
  values: { item: CalendarMeasurement["item"]; value: CalendarMeasurement["values"][number] }[];
};

/** 項目ごとに届いた値を、入力した記録ごとにまとめ直す。古い順 */
export function recordsOf(measurements: CalendarMeasurement[], slot: Slot): MeasuredRecord[] {
  const records = new Map<number, MeasuredRecord>();
  for (const { categoryName, item, values } of measurements) {
    for (const value of values) {
      const at = toLocal(value.recordedAt);
      if (!isIn(at, slot)) continue;
      const id = value.measurementRecordId;
      const record = records.get(id) ?? { id, category: categoryName, at, by: value.recordedByName, values: [] };
      record.values.push({ item, value });
      records.set(id, record);
    }
  }
  return [...records.values()].sort((a, b) => a.at.localeCompare(b.at) || a.id - b.id);
}

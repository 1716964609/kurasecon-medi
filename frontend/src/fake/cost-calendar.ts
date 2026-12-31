import { additionsOn } from "@/lib/rehabilitation";
import { costMasters } from "./billing";
import { orderAccounting } from "./calculate";
import { dpcData } from "./dpc";
import type { CostMasters } from "./order-costs";
import { orderCosts } from "./order-costs";
import { orders } from "./orders";
import type { CostCalendar, CostRow, DpcClassification, Hospitalization, Order } from "./types";
import { wardData } from "./ward";

// 毎日 3 時の取り込み（UC-064）の簡単な写し。照射、輸血、リハビリの点数は docs/score-references.md の値で、
// ほかの点数と食事の標準負担額は見本である。

const FEES: Record<string, number> = { 一般: 1500, 療養: 1200 };
const MEAL_BURDEN = 500;
const DAY_MS = 86_400_000;
/** 疾患別リハビリテーション料（Ⅰ）の 1 単位 */
const REHABILITATION_FEES: Record<string, number> = {
  心大血管: 205,
  脳血管: 245,
  廃用症候群: 180,
  運動器: 185,
  呼吸器: 175,
};
/** 見本では、実施の記録の代わりに、毎日 2 単位とする */
const UNITS_PER_DAY = 2;

const toDate = (month: string, day: number) => `${month}-${String(day).padStart(2, "0")}`;
export const daysIn = (month: string) =>
  new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5, 7)), 0)).getUTCDate();

function eachDay(month: string, from: string, until: string, count: (date: string) => number) {
  const counts: Record<number, number> = {};
  for (let day = 1; day <= daysIn(month); day++) {
    const date = toDate(month, day);
    if (date >= from && date <= until) counts[day] = count(date);
  }
  return Object.fromEntries(Object.entries(counts).filter(([, value]) => value > 0));
}

type NewRow = Omit<CostRow, "id">;
const row = (values: Pick<NewRow, "code" | "name" | "unitPrice" | "counts"> & Partial<NewRow>): NewRow => ({
  unit: "点",
  bundling: "自動",
  isAuto: true,
  ...values,
});

/** 入院料。DPC の対象なら、期間ごとに 1 日あたりの点数が下がる（BR-175） */
function basicRows(stay: Hospitalization, month: string, until: string, classification?: DpcClassification): NewRow[] {
  const ward = wardData.wards.find((w) => w.id === wardData.rooms.find((r) => r.id === stay.roomId)?.wardId)!;
  const from = stay.admittedOn!;
  if (!ward.isDpc || !classification)
    return [
      row({
        code: "90",
        name: `${ward.type}病棟入院料`,
        unitPrice: FEES[ward.type],
        counts: eachDay(month, from, until, () => 1),
      }),
    ];
  const dayOf = (date: string) => Math.round((Date.parse(date) - Date.parse(stay.countedFrom ?? from)) / DAY_MS) + 1;
  return classification.points.flatMap((points, index) => {
    const start = index === 0 ? 0 : classification.days[index - 1];
    const counts = eachDay(month, from, until, (date) =>
      dayOf(date) > start && dayOf(date) <= classification.days[index] ? 1 : 0,
    );
    return Object.keys(counts).length > 0
      ? [
          row({
            code: "93",
            name: `DPC 包括評価　期間${["Ⅰ", "Ⅱ", "Ⅲ"][index]}`,
            note: classification.name,
            unitPrice: points,
            counts,
          }),
        ]
      : [];
  });
}

function orderRows(order: Order, month: string, until: string, isDpc: boolean): NewRow[] {
  if (order.status !== "有効" || !order.startDate) return [];
  const from = order.startDate;
  const last = order.endDate && order.endDate < until ? order.endDate : until;
  const bundledInto = isDpc ? "DPC" : undefined;
  switch (order.kind) {
    case "食事":
      return [
        row({
          code: "97",
          name: "食事の標準負担額",
          note: order.values.therapeutic,
          unitPrice: MEAL_BURDEN,
          unit: "円",
          counts: eachDay(month, from, last, (date) =>
            date === from ? { 朝: 3, 昼: 2, 夕: 1 }[order.values.startMeal as "朝"]! : 3,
          ),
        }),
      ];
    case "注射":
      return [
        row({
          code: "33",
          name: order.values.medicine,
          note: order.values.technique,
          unitPrice: 80,
          bundledInto,
          counts: eachDay(month, from, last, () => order.values.times.split("、").length),
        }),
      ];
    case "リハビリ":
      return rehabilitationRows(order.values, month, from, last);
    case "検体検査":
      return order.tests.map((test) =>
        row({
          code: "60",
          name: test,
          unitPrice: 20,
          bundledInto,
          counts: eachDay(month, from, last, (d) => (d === from ? 1 : 0)),
        }),
      );
    default:
      return [];
  }
}

/** 加算は、リハビリテーション料と同じ数量で、日ごとに付く（BR-269） */
function rehabilitationRows(values: Record<string, string>, month: string, from: string, last: string): NewRow[] {
  const base = row({
    code: "80",
    name: `${values.category}リハ（Ⅰ）`,
    note: "疾患別リハビリテーション料",
    unitPrice: REHABILITATION_FEES[values.category],
    counts: eachDay(month, from, last, () => UNITS_PER_DAY),
  });
  const additions = new Map<string, NewRow>();
  for (const [day, units] of Object.entries(base.counts)) {
    for (const { name, points } of additionsOn(values, toDate(month, Number(day)))) {
      const key = `${name}/${points}`;
      const addition =
        additions.get(key) ??
        row({ code: "80", name: `${name}　${points}点`, note: values.category, unitPrice: points, counts: {} });
      additions.set(key, { ...addition, counts: { ...addition.counts, [day]: units } });
    }
  }
  return [base, ...additions.values()];
}

/** 照射は実施した日、輸血は開始日に付ける。画像診断は DPC に含まれる */
function costRows(
  orders: Order[],
  others: Order[],
  month: string,
  until: string,
  isDpc: boolean,
  masters: CostMasters,
): NewRow[] {
  return orderCosts(orders, others, masters)
    .units.filter(({ on }) => on.startsWith(month) && on <= until)
    .map(({ on, code, name, note, points }) =>
      row({
        code,
        name,
        note,
        unitPrice: points,
        bundledInto: isDpc && code === "70" ? "DPC" : undefined,
        counts: { [Number(on.slice(8, 10))]: 1 },
      }),
    );
}

type Source = { orders: Order[]; masters?: CostMasters; codings?: typeof dpcData.dpcCodings };

/** orders には、月ごとの回数を数えるために、すべてのオーダーを渡す */
export function calculateCalendar(
  stay: Hospitalization,
  month: string,
  until: string,
  { orders: allOrders, masters = costMasters, codings = dpcData.dpcCodings }: Source,
): Pick<CostCalendar, "rows" | "problems"> {
  const valid = allOrders.filter((o) => o.patientId === stay.patientId && o.status === "有効");
  const stayOrders = valid.filter((o) => o.hospitalizationId === stay.id);
  const others = valid.filter((o) => o.hospitalizationId !== stay.id);
  const coding = codings.find((c) => c.hospitalizationId === stay.id && !c.feeForServiceReason);
  const classification = dpcData.dpcClassifications.find((c) => c.code === coding?.code);
  const room = wardData.rooms.find((r) => r.id === stay.roomId);
  const lastDay = stay.dischargedOn && stay.dischargedOn < until ? stay.dischargedOn : until;

  const rows = [
    ...basicRows(stay, month, lastDay, classification),
    ...stayOrders.flatMap((order) => orderRows(order, month, lastDay, classification !== undefined)),
    ...costRows(stayOrders, others, month, lastDay, classification !== undefined, masters),
    ...(room && room.extraCharge > 0
      ? [
          row({
            code: "95",
            name: "差額ベッド（個室）",
            unitPrice: room.extraCharge,
            unit: "円",
            counts: eachDay(month, stay.admittedOn!, lastDay, () => 1),
          }),
        ]
      : []),
  ];
  const due = stayOrders.filter((o) => o.startDate?.startsWith(month) && o.startDate <= lastDay);
  return {
    rows: rows
      .filter((r) => Object.keys(r.counts).length > 0)
      .map((r, index) => ({ ...r, id: `auto-${index + 1}` }))
      .sort((a, b) => a.code.localeCompare(b.code)),
    problems: orderAccounting(due, [...others, ...stayOrders], masters).problems.map((problem) => ({
      ...problem,
      day: Number(due.find((o) => problem.id.startsWith(`order-${o.id}-`))?.startDate?.slice(8, 10)),
    })),
  };
}

export function createCalendar(
  stay: Hospitalization,
  month: string,
  until: string,
  source: Source = { orders },
  values: Partial<CostCalendar> = {},
): CostCalendar {
  const { rows, problems } = calculateCalendar(stay, month, until, source);
  return {
    id: `${stay.id}-${month}`,
    hospitalizationId: stay.id,
    month,
    isLocked: false,
    syncedUntil: until,
    rows,
    conflicts: [],
    revisions: [],
    ...values,
    problems: [...(values.problems ?? []), ...problems],
  };
}

const stayOf = (id: string) => wardData.hospitalizations.find((h) => h.id === id)!;
const YESTERDAY = "2027-03-08";

const costCalendars: CostCalendar[] = [
  createCalendar(stayOf("1"), "2027-02", "2027-02-28", undefined, { isLocked: true }),
  createCalendar(stayOf("1"), "2027-03", YESTERDAY),
  createCalendar(stayOf("2"), "2027-03", YESTERDAY, undefined, {
    problems: [
      {
        id: "1",
        severity: "赤",
        message: "DPC の分類が決まっていません。主治医に確かめてください。",
        isResolved: false,
      },
      {
        id: "2",
        severity: "黄",
        message: "早期リハビリテーション加算の起算日が、入院日と違います。",
        day: 8,
        isResolved: false,
      },
    ],
  }),
  createCalendar(stayOf("3"), "2027-03", YESTERDAY, undefined, {
    conflicts: [
      {
        id: "1",
        reason: "取り込み後のオーダー変更",
        content: "注射「見本抗菌薬 1g」の終了日が、3 月 10 日に変わりました。",
      },
    ],
    problems: [
      {
        id: "1",
        severity: "黄",
        message: "3 月 5 日の点滴に、実施の記録がありません。",
        day: 5,
        isResolved: false,
      },
    ],
  }),
  createCalendar(stayOf("4"), "2027-03", YESTERDAY),
  createCalendar(stayOf("6"), "2027-02", "2027-02-28"),
  createCalendar(stayOf("6"), "2027-03", YESTERDAY, undefined, {
    problems: [
      {
        id: "1",
        severity: "黄",
        message: "入院が 90 日を超えます。特定入院基本料への切り替えを確かめてください。",
        isResolved: false,
      },
    ],
  }),
  createCalendar(stayOf("7"), "2027-02", "2027-02-28"),
  createCalendar(stayOf("7"), "2027-03", YESTERDAY),
  createCalendar(stayOf("8"), "2027-01", "2027-01-31", undefined, { isLocked: true }),
];

export const costCalendarData = { costCalendars };

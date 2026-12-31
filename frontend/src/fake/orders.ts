import { ACUTE_STATES } from "@/lib/rehabilitation";
import type { DosageUsage, Medicine, Order, OrderContent, OrderSet, OrderStatus } from "./types";

/** 妊婦と授乳婦の印は見本 */
const medicine = (
  id: string,
  name: string,
  dosageForm: Medicine["dosageForm"],
  unit: string,
  defaultDose: number,
  price: number,
  isOtcSimilar = false,
): Medicine => ({ id, name, dosageForm, unit, defaultDose, price, isOtcSimilar });

/** 会計依頼で選べる器材。見本の名前 */
export const equipment = ["見本カテーテル 14Fr", "見本ガーゼ", "見本固定用テープ"];

// 薬価と対象薬の印は見本。本物は UC-004 と UC-006 で取り込む
export const medicines = {
  amlodipine: medicine("1", "アムロジピン錠5mg", "内用", "錠", 1, 10),
  carbocisteine: medicine("2", "カルボシステイン錠500mg", "内用", "錠", 3, 10),
  acetaminophen: medicine("3", "アセトアミノフェン錠500mg", "内用", "錠", 1, 10),
  loxoprofen: medicine("4", "ロキソプロフェンNa錠60mg", "内用", "錠", 3, 10),
  rebamipide: medicine("5", "レバミピド錠100mg", "内用", "錠", 3, 10),
  metformin: medicine("6", "メトホルミン塩酸塩錠250mg", "内用", "錠", 2, 10),
  loxoprofenTape: {
    ...medicine("7", "ロキソプロフェンNaテープ100mg", "外用", "枚", 14, 20, true),
    excludesPregnant: true,
  },
  heparinoid: medicine("8", "ヘパリン類似物質クリーム0.3%", "外用", "g", 25, 20, true),
  narcotic: { ...medicine("9", "見本麻薬徐放錠10mg", "内用", "錠", 2, 100), isNarcotic: true },
};

const usage = (name: string, dosageForm: Medicine["dosageForm"], isAsNeeded = false): DosageUsage => ({
  name,
  dosageForm,
  isAsNeeded,
});

export const usages = {
  afterBreakfast: usage("1日1回 朝食後", "内用"),
  twiceDaily: usage("1日2回 朝夕食後", "内用"),
  afterMeals: usage("1日3回 毎食後", "内用"),
  onFever: usage("発熱時", "内用", true),
  onPain: usage("疼痛時", "内用", true),
  patch: usage("1日1回 貼付", "外用"),
  apply: usage("1日2回 塗布", "外用"),
};

const DOCTOR = "見本 次郎";
const NURSE = "例示 ゆき";

function order(
  id: string,
  patientId: string,
  startDate: string | undefined,
  status: OrderStatus,
  content: OrderContent,
  values: Partial<Pick<Order, "sessionId" | "hospitalizationId" | "endDate" | "enteredBy" | "isPerformed">>,
): Order {
  const enteredBy = values.enteredBy ?? DOCTOR;
  const entered = {
    status: enteredBy === NURSE ? ("未承認" as const) : ("未受諾" as const),
    by: enteredBy,
    // 先の日付のオーダーも、入力したのは今日まで
    at: `${startDate && startDate < "2027-03-09" ? startDate : "2027-03-08"}T09:00`,
  };
  return {
    id,
    patientId,
    startDate,
    status,
    enteredBy,
    history:
      status === entered.status ? [entered] : [entered, { status, by: NURSE, at: `${entered.at.slice(0, 10)}T09:30` }],
    ...values,
    ...content,
  };
}

const outpatientOrders: Order[] = [
  order(
    "1",
    "5",
    "2026-12-01",
    "有効",
    {
      kind: "処方",
      dispensing: "院外",
      rps: [{ items: [{ medicine: medicines.loxoprofenTape, dose: 14 }], usage: usages.patch }],
    },
    { sessionId: "52", enteredBy: "架空 あゆみ" },
  ),
  order(
    "2",
    "5",
    "2027-01-12",
    "有効",
    { kind: "検体検査", tests: ["HbA1c", "脂質"] },
    { sessionId: "53", isPerformed: true },
  ),
  order(
    "3",
    "5",
    "2027-02-09",
    "有効",
    {
      kind: "処方",
      dispensing: "院外",
      rps: [
        { items: [{ medicine: medicines.amlodipine, dose: 1 }], usage: usages.afterBreakfast, days: 28 },
        { items: [{ medicine: medicines.loxoprofenTape, dose: 14 }], usage: usages.patch },
      ],
    },
    { sessionId: "54" },
  ),
  order("4", "5", "2027-03-09", "未受諾", { kind: "検体検査", tests: ["血算", "CRP"] }, { sessionId: "105" }),
  order(
    "5",
    "3",
    "2027-03-09",
    "有効",
    {
      kind: "処方",
      dispensing: "院外",
      rps: [
        { items: [{ medicine: medicines.heparinoid, dose: 25, otcJudgement: { result: "○" } }], usage: usages.apply },
      ],
    },
    { sessionId: "103", enteredBy: "例示 誠" },
  ),
  order(
    "6",
    "4",
    "2027-03-09",
    "有効",
    {
      kind: "処方",
      dispensing: "院内",
      rps: [
        { items: [{ medicine: medicines.amlodipine, dose: 1 }], usage: usages.afterBreakfast, days: 28 },
        {
          items: [{ medicine: medicines.loxoprofenTape, dose: 14, otcJudgement: { result: "○" } }],
          usage: usages.patch,
        },
      ],
    },
    { sessionId: "104" },
  ),
  order("7", "4", "2027-03-09", "有効", { kind: "検体検査", tests: ["血算"] }, { sessionId: "104", isPerformed: true }),
  order(
    "8",
    "1",
    "2027-03-09",
    "有効",
    {
      kind: "処方",
      dispensing: "院外",
      rps: [{ items: [{ medicine: medicines.amlodipine, dose: 1 }], usage: usages.afterBreakfast, days: 28 }],
    },
    { sessionId: "101" },
  ),
  order(
    "9",
    "2",
    "2027-03-09",
    "有効",
    { kind: "照射", values: { equipment: "一般撮影", part: "腰椎", directions: "正面、側面", imageCount: "2" } },
    { sessionId: "102", enteredBy: "架空 あゆみ", isPerformed: true },
  ),
];

const inpatientOrders: Order[] = [
  order(
    "21",
    "13",
    "2027-03-04",
    "有効",
    {
      kind: "注射",
      values: {
        medicine: "見本抗菌薬 1g",
        dose: "1",
        mixMedicine: "生理食塩液 100mL",
        mixDose: "1",
        technique: "点滴注射",
        speed: "30分",
        times: "9:00、21:00",
      },
    },
    { hospitalizationId: "3", endDate: "2027-03-10", isPerformed: true },
  ),
  order(
    "22",
    "13",
    "2027-03-09",
    "有効",
    {
      kind: "注射",
      values: { medicine: "見本輸液 500mL", dose: "1", technique: "点滴注射", speed: "60mL/h", times: "10:00" },
    },
    { hospitalizationId: "3", endDate: "2027-03-12" },
  ),
  order(
    "23",
    "13",
    "2027-03-10",
    "未受諾",
    { kind: "検体検査", tests: ["血算", "CRP", "肝機能"] },
    { hospitalizationId: "3" },
  ),
  order(
    "24",
    "12",
    "2027-03-08",
    "有効",
    {
      kind: "リハビリ",
      values: {
        category: "運動器",
        diagnosis: "右大腿骨頸部骨折",
        countedFromKind: "手術日",
        countedFrom: "2027-03-08",
        therapies: "理学療法、作業療法",
        additionTarget: "対象",
        additionFromKind: "手術日",
        additionFrom: "2027-03-08",
        earlyFrom: "2027-03-07",
        acutePeriods: JSON.stringify([{ state: `ア：${ACUTE_STATES.ア}`, startedOn: "2027-03-08" }]),
      },
    },
    { hospitalizationId: "2", endDate: "2027-04-07", isPerformed: true, enteredBy: "架空 あゆみ" },
  ),
  order(
    "25",
    "12",
    "2027-03-10",
    "有効",
    {
      kind: "照射",
      values: { equipment: "一般撮影", part: "股関節", side: "右", directions: "正面、側面", imageCount: "2" },
    },
    { hospitalizationId: "2", enteredBy: "架空 あゆみ" },
  ),
  order(
    "26",
    "12",
    "2027-03-07",
    "有効",
    {
      kind: "食事",
      values: { startMeal: "夕", staple: "軟飯", side: "一口大", drink: "お茶" },
    },
    { hospitalizationId: "2", isPerformed: true, enteredBy: "架空 あゆみ" },
  ),
  order(
    "27",
    "12",
    "2027-03-09",
    "未承認",
    { kind: "会計依頼", values: { item: "創傷処置", quantity: "1" } },
    { hospitalizationId: "2", enteredBy: NURSE },
  ),
  order(
    "28",
    "11",
    "2027-03-09",
    "有効",
    {
      kind: "注射",
      values: { medicine: "見本利尿薬 20mg", dose: "1", technique: "静脈内注射", times: "9:00" },
    },
    { hospitalizationId: "1", endDate: "2027-03-11" },
  ),
  order(
    "29",
    "11",
    "2027-02-22",
    "有効",
    {
      kind: "食事",
      values: {
        startMeal: "昼",
        therapeutic: "腎臓食",
        specialMeal: "治療食",
        specialMealDisease: "心不全",
        staple: "米飯",
        side: "常菜",
      },
    },
    { hospitalizationId: "1", isPerformed: true },
  ),
  order(
    "30",
    "11",
    undefined,
    "準備中",
    { kind: "生体検査", values: { item: "心エコー", undecided: "はい" } },
    { hospitalizationId: "1" },
  ),
  order(
    "31",
    "16",
    "2027-03-09",
    "取消未承認",
    { kind: "生体検査", values: { item: "心電図" } },
    { hospitalizationId: "6", enteredBy: DOCTOR },
  ),
  order(
    "32",
    "14",
    "2027-03-09",
    "未受諾",
    {
      kind: "処方",
      dispensing: "院内",
      category: "臨時",
      rps: [
        { items: [{ medicine: medicines.metformin, dose: 2 }], usage: usages.twiceDaily, days: 14 },
        { items: [{ medicine: medicines.amlodipine, dose: 1 }], usage: usages.afterBreakfast, days: 14 },
      ],
    },
    { hospitalizationId: "4" },
  ),
  order(
    "33",
    "13",
    "2027-03-05",
    "有効",
    {
      kind: "処方",
      dispensing: "院内",
      category: "臨時",
      rps: [
        { items: [{ medicine: medicines.carbocisteine, dose: 3 }], usage: usages.afterMeals, days: 7 },
        { items: [{ medicine: medicines.acetaminophen, dose: 1 }], usage: usages.onFever, repeatCount: 5 },
      ],
    },
    { hospitalizationId: "3", isPerformed: true },
  ),
  order(
    "34",
    "13",
    "2027-03-04",
    "有効",
    { kind: "検体検査", tests: ["血算", "CRP", "腎機能"], isUrgent: true },
    { hospitalizationId: "3", isPerformed: true },
  ),
  order(
    "41",
    "13",
    "2027-03-07",
    "有効",
    { kind: "検体検査", tests: ["血算", "CRP"] },
    { hospitalizationId: "3", isPerformed: true },
  ),
  order(
    "35",
    "13",
    "2027-03-04",
    "有効",
    { kind: "照射", values: { equipment: "一般撮影", part: "胸部", directions: "正面、側面", imageCount: "2" } },
    { hospitalizationId: "3", isPerformed: true },
  ),
  order(
    "36",
    "13",
    "2027-03-04",
    "有効",
    { kind: "食事", values: { startMeal: "夕", staple: "全粥", side: "きざみ" } },
    { hospitalizationId: "3", isPerformed: true, endDate: "2027-03-07" },
  ),
  order(
    "37",
    "13",
    "2027-03-08",
    "有効",
    { kind: "食事", values: { startMeal: "朝", staple: "米飯", side: "常菜", drink: "お茶" } },
    { hospitalizationId: "3", isPerformed: true },
  ),
  order(
    "38",
    "12",
    "2027-03-08",
    "有効",
    {
      kind: "処方",
      dispensing: "院内",
      category: "臨時",
      rps: [
        {
          items: [
            { medicine: medicines.loxoprofen, dose: 3 },
            { medicine: medicines.rebamipide, dose: 3 },
          ],
          usage: usages.afterMeals,
          days: 7,
        },
      ],
    },
    { hospitalizationId: "2", enteredBy: "架空 あゆみ", isPerformed: true },
  ),
  order(
    "39",
    "11",
    "2027-02-22",
    "有効",
    {
      kind: "処方",
      dispensing: "院内",
      category: "定期",
      rps: [{ items: [{ medicine: medicines.amlodipine, dose: 1 }], usage: usages.afterBreakfast, days: 14 }],
    },
    { hospitalizationId: "1", isPerformed: true },
  ),
  order(
    "40",
    "11",
    "2027-03-08",
    "有効",
    {
      kind: "処方",
      dispensing: "院内",
      category: "定期",
      rps: [{ items: [{ medicine: medicines.amlodipine, dose: 1 }], usage: usages.afterBreakfast, days: 14 }],
    },
    { hospitalizationId: "1" },
  ),
  order(
    "42",
    "13",
    "2027-03-05",
    "有効",
    {
      kind: "リハビリ",
      values: {
        category: "呼吸器",
        diagnosis: "肺炎",
        countedFromKind: "治療開始日",
        countedFrom: "2027-03-05",
        therapies: "理学療法",
        理学療法: "呼吸の練習、起き上がりの練習",
        additionTarget: "対象",
        additionFromKind: "発症日",
        additionFrom: "2027-03-03",
        earlyFrom: "2027-03-04",
      },
    },
    { hospitalizationId: "3", endDate: "2027-04-02", isPerformed: true },
  ),
  order(
    "43",
    "11",
    "2027-03-06",
    "有効",
    { kind: "輸血", values: { product: "見本赤血球液 2単位", units: "4", time: "10:00" } },
    { hospitalizationId: "1", isPerformed: true },
  ),
];

export const orders: Order[] = [...outpatientOrders, ...inpatientOrders];

export const orderSets: OrderSet[] = [
  {
    id: "1",
    folder: "内科",
    name: "かぜの診察",
    use: "外来診療録",
    startDate: "2026-06-01",
    record: "S：\nO：咽頭の発赤　　、呼吸音　　\nA：急性上気道炎\nP：対症療法",
    diseases: ["急性上気道炎"],
    orders: [
      {
        kind: "処方",
        dispensing: "院外",
        rps: [
          { items: [{ medicine: medicines.carbocisteine, dose: 3 }], usage: usages.afterMeals, days: 5 },
          { items: [{ medicine: medicines.acetaminophen, dose: 1 }], usage: usages.onFever, repeatCount: 5 },
        ],
      },
    ],
    retiredItems: [],
  },
  {
    id: "2",
    folder: "内科",
    name: "肺炎の入院",
    use: "入院オーダー",
    startDate: "2026-06-01",
    diseases: [],
    orders: [
      { kind: "検体検査", tests: ["血算", "CRP", "腎機能"] },
      { kind: "照射", values: { equipment: "一般撮影", part: "胸部", directions: "正面、側面", imageCount: "2" } },
      {
        kind: "注射",
        values: { medicine: "見本抗菌薬 1g", dose: "1", technique: "点滴注射", speed: "30分", times: "9:00、21:00" },
      },
    ],
    retiredItems: ["旧・動脈血の検査"],
  },
  {
    id: "3",
    folder: "看護",
    name: "創傷の処置一式",
    use: "会計依頼",
    startDate: "2026-06-01",
    diseases: [],
    orders: [{ kind: "会計依頼", values: { item: "創傷処置", quantity: "1" } }],
    retiredItems: [],
  },
  {
    id: "4",
    folder: "会計",
    name: "採血と心電図",
    use: "会計",
    startDate: "2026-06-01",
    diseases: [],
    orders: [],
    procedures: [
      { name: "静脈採血料", count: 1 },
      { name: "末梢血液一般検査", count: 1 },
      { name: "心電図", count: 1 },
    ],
    retiredItems: [],
  },
];

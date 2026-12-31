import { SEPARATOR, YES, type FormField, type FormValues } from "@/components/form-dialog";
import type { FakeData } from "@/fake/data";
import { isScan } from "@/fake/order-costs";
import type { DetailOrderKind, ImagingMethod, MealItem, Order, OrderContent } from "@/fake/types";
import { addDays, formatShortDate, formatTime } from "@/lib/format";
import { ACUTE_STATES, additionLimits, parseAcutePeriods } from "@/lib/rehabilitation";

// D08 のうち、処方以外の 8 種類。どれも同じ部品（FormDialog）で入力し、違いはこの表だけで表す（NFR-032）。

export type FormOrderKind = DetailOrderKind | "検体検査";
export type OrderScope = "外来" | "入院";

type Context = { data: FakeData; scope: OrderScope };
type OrderForm = {
  description?: string;
  fields: (context: Context) => FormField[];
  validate?: (values: FormValues, context: Context) => Record<string, string | undefined>;
  onValuesChange?: (values: FormValues, changed: string) => FormValues;
};

export const MEALS = ["朝", "昼", "夕"] as const;
const THERAPIES = ["理学療法", "作業療法", "言語聴覚療法"] as const;
const THERAPY_EXAMPLES = {
  理学療法: "例：関節可動域訓練、筋力増強訓練",
  作業療法: "例：着替えと入浴の練習",
  言語聴覚療法: "例：飲み込みの練習",
};
const SIDES = ["右", "左", "両側"];
/** 手技料を別に算定しないときも、選んでもらう（BR-258） */
const CONTRAST_METHODS = ["点滴注射", "動脈注射", "注腸", "その他の注入", "嚥下造影", "手技なし"];
const COUNTED_FROM_KINDS = ["発症日", "手術日", "急性増悪日"];
const ONLY_PRODUCT = "市販の流動食";

const undecided = (values: FormValues) => values.undecided === YES;
const isDone = (values: FormValues) => values.isDone === YES;
const period: FormField[] = [
  { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
  { name: "endDate", label: "終了日", type: "date", width: "half" },
];

const isAdditionTarget = (v: FormValues) => v.additionTarget === "対象";
const acuteLabel = (state: string) => `${state}：${ACUTE_STATES[state]}`;

/** 早期、初期、急性期、休日の加算に使う項目（BR-104、BR-259～262） */
const ADDITION_FIELDS: FormField[] = [
  {
    name: "additionTarget",
    label: "早期、初期、急性期、休日の加算",
    type: "select",
    options: ["対象", "対象外"],
    required: true,
    width: "half",
  },
  {
    name: "earlyFrom",
    label: "入院日（転院なら前の病院）",
    type: "date",
    required: true,
    width: "half",
    when: isAdditionTarget,
  },
  {
    name: "additionFromKind",
    label: "加算の起算日の種別",
    type: "select",
    options: COUNTED_FROM_KINDS,
    required: true,
    width: "half",
    when: isAdditionTarget,
  },
  {
    name: "additionFrom",
    label: "加算の起算日",
    type: "date",
    required: true,
    width: "half",
    when: isAdditionTarget,
  },
  {
    name: "acutePeriods",
    label: "急性期の対象の状態",
    type: "rows",
    columns: [
      {
        name: "state",
        label: "状態",
        type: "select",
        options: Object.keys(ACUTE_STATES).map(acuteLabel),
        required: true,
      },
      { name: "startedOn", label: "開始日", type: "date", required: true, width: "third" },
      { name: "endedOn", label: "終了日", type: "date", width: "third", when: (v) => v.isSuspected !== YES },
      {
        name: "isSuspected",
        label: "疑い（初日だけ）",
        type: "check",
        width: "third",
        when: (v) => !!v.state?.startsWith("エ"),
      },
    ],
    when: isAdditionTarget,
  },
];

function acutePeriodError(value: string | undefined) {
  const periods = parseAcutePeriods(value);
  if (periods.some((p) => !p.state || !p.startedOn)) return "状態と開始日を入れてください。";
  if (periods.some((p) => p.endedOn && p.endedOn < p.startedOn!)) return "終了日は、開始日より前にはできません。";
  const overlaps = periods.some((a, i) =>
    periods.some(
      (b, j) =>
        i < j &&
        a.state === b.state &&
        (!b.endedOn || a.startedOn! <= b.endedOn) &&
        (!a.endedOn || b.startedOn! <= a.endedOn),
    ),
  );
  return overlaps ? "同じ状態の期間が重なっています。" : undefined;
}

function sheetsOf({ directions, side }: FormValues) {
  const count = directions ? directions.split(SEPARATOR).length : 0;
  return count > 0 ? String(count * (side === "両側" ? 2 : 1)) : "";
}

export const ORDER_FORMS: Record<FormOrderKind, OrderForm> = {
  注射: {
    description: "目的の違う注射は、オーダーを分けてください。",
    fields: ({ data, scope }) => [
      // 病棟の配置薬を先に使ったとき、オーダーと実施の記録を同時に作る（UC-037 の A2）
      ...(scope === "入院"
        ? [
            { name: "isDone", label: "もう投薬した（オーダーと実施の記録を同時に作る）", type: "check" } as const,
            {
              name: "performedAt",
              label: "実施日時",
              type: "datetime-local",
              required: true,
              width: "half",
              when: isDone,
            } as const,
            {
              name: "unverifiedReason",
              label: "バーコードで確かめていない理由",
              required: true,
              width: "half",
              when: isDone,
            } as const,
          ]
        : []),
      ...period.map((field) => ({ ...field, when: (v: FormValues) => !isDone(v) })),
      {
        name: "medicine",
        label: "薬剤",
        type: "search",
        options: data.injectionMedicines,
        required: true,
        width: "half",
      },
      { name: "dose", label: "用量", type: "number", unit: "本", required: true, width: "half" },
      { name: "mixMedicine", label: "混ぜる薬剤", type: "search", options: data.injectionMedicines, width: "half" },
      { name: "mixDose", label: "用量", type: "number", unit: "本", width: "half", when: (v) => !!v.mixMedicine },
      {
        name: "technique",
        label: "手技",
        type: "select",
        options: ["点滴注射", "静脈内注射", "皮下注射", "筋肉内注射"],
        required: true,
        width: "half",
      },
      { name: "speed", label: "速度", placeholder: "例：60mL/h", width: "half" },
      {
        name: "times",
        label: "投与時刻",
        type: "multi",
        options: ["9:00", "10:00", "13:00", "18:00", "21:00"],
        required: true,
        when: (v) => !isDone(v),
      },
      {
        name: "interval",
        label: "隔日のとき、間に空ける日数",
        type: "number",
        unit: "日",
        width: "half",
        when: (v) => !isDone(v),
      },
      { name: "note", label: "備考", width: "half" },
    ],
    validate: (values, { data }) => ({
      endDate:
        !isDone(values) && values.endDate && values.endDate < values.startDate
          ? "開始日より前にはできません。"
          : undefined,
      performedAt: isDone(values) && values.performedAt > data.now ? "未来の日時は記録できません。" : undefined,
    }),
  },
  検体検査: {
    fields: ({ data }) => [
      { name: "startDate", label: "採取日", type: "date", required: true, width: "half" },
      { name: "isUrgent", label: "至急", type: "check", width: "half" },
      {
        name: "tests",
        label: "検査項目",
        type: "multi",
        ...groupTests(data),
        required: true,
      },
    ],
  },
  生体検査: {
    fields: () => [
      {
        name: "item",
        label: "検査項目",
        type: "select",
        options: ["心電図", "心エコー", "腹部エコー", "肺機能"],
        required: true,
      },
      { name: "startDate", label: "実施日", type: "date", required: true, width: "half", when: (v) => !undecided(v) },
      { name: "undecided", label: "日付未定", type: "check", width: "half" },
      { name: "note", label: "備考" },
    ],
  },
  照射: {
    description: "装置が違うときは、オーダーを 1 件ずつ分けてください。",
    fields: ({ data }) => {
      const methodOf = (v: FormValues) => data.imagingDevices.find((d) => d.name === v.equipment)?.method;
      const isXray = (v: FormValues) => !!v.equipment && methodOf(v) !== "透視" && !isScan(methodOf(v));
      const needsContrast = (v: FormValues) => methodOf(v) === "造影剤使用撮影" || v.usesContrast === YES;
      const optionsOf = (kind: "部位" | "方向" | "条件", method?: ImagingMethod) =>
        data.imagingOptions.filter((o) => o.kind === kind && (method ? !o.method || o.method === method : !o.method));
      const names = (kind: "方向" | "条件") => optionsOf(kind).map((o) => o.name);
      return [
        { name: "startDate", label: "実施日", type: "date", required: true, width: "half" },
        {
          name: "equipment",
          label: "装置",
          type: "select",
          options: data.imagingDevices.map((d) => d.name),
          required: true,
          width: "half",
        },
        ...data.imagingDevices.map((device): FormField => ({
          name: "part",
          label: "部位",
          type: "select",
          // 乳房撮影のように、専用の部位があれば、それだけを出す
          options: (data.imagingOptions.some((o) => o.method === device.method)
            ? data.imagingOptions.filter((o) => o.kind === "部位" && o.method === device.method)
            : optionsOf("部位")
          ).map((o) => o.name),
          required: true,
          width: "half",
          when: (v) => v.equipment === device.name,
        })),
        {
          name: "side",
          label: "左右",
          type: "select",
          options: SIDES,
          required: true,
          width: "half",
          when: (v) => data.imagingOptions.some((o) => o.name === v.part && o.hasLaterality),
        },
        { name: "directions", label: "方向", type: "multi", options: names("方向"), when: isXray },
        { name: "imageCount", label: "枚数", type: "number", unit: "枚", required: true, width: "half", when: isXray },
        { name: "condition", label: "撮影条件", type: "multi", options: names("条件") },
        { name: "usesContrast", label: "造影剤を使う", type: "check", when: (v) => isScan(methodOf(v)) },
        {
          name: "contrastMethod",
          label: "造影の方法",
          type: "select",
          options: CONTRAST_METHODS,
          required: true,
          when: (v) => methodOf(v) === "造影剤使用撮影",
        },
        {
          name: "contrastMedicine",
          label: "造影剤",
          type: "select",
          options: data.contrastMedicines.map((m) => m.name),
          required: true,
          width: "half",
          when: needsContrast,
        },
        {
          name: "contrastQuantity",
          label: "量",
          type: "number",
          unit: "mL",
          required: true,
          width: "half",
          when: needsContrast,
        },
        { name: "note", label: "補足" },
      ];
    },
    // 枚数は、方向の数から始める。両側なら 2 倍にする（BR-257）
    onValuesChange: (values, changed) => {
      if (changed === "equipment")
        return { startDate: values.startDate, equipment: values.equipment, note: values.note ?? "" };
      if (changed === "part") return { ...values, side: "", imageCount: sheetsOf({ ...values, side: "" }) };
      return changed === "directions" || changed === "side" ? { ...values, imageCount: sheetsOf(values) } : values;
    },
    validate: ({ imageCount }) => ({
      imageCount: imageCount && !/^[1-9]\d?$/.test(imageCount) ? "1～99 の整数にしてください。" : undefined,
    }),
  },
  リハビリ: {
    fields: ({ scope }) => [
      {
        name: "category",
        label: "疾患別の区分",
        type: "select",
        options: ["心大血管", "脳血管", "廃用症候群", "運動器", "呼吸器"],
        required: true,
        width: "half",
      },
      { name: "diagnosis", label: "診断名", required: true, width: "half" },
      {
        name: "countedFromKind",
        label: "起算日の種別",
        type: "select",
        options: [...COUNTED_FROM_KINDS, "治療開始日"],
        required: true,
        width: "half",
      },
      { name: "countedFrom", label: "起算日", type: "date", required: true, width: "half" },
      {
        name: "therapies",
        label: "療法",
        type: "multi",
        options: THERAPIES,
        required: true,
      },
      ...THERAPIES.map((therapy): FormField => ({
        name: therapy,
        label: `${therapy}の内容と備考`,
        placeholder: THERAPY_EXAMPLES[therapy],
        maxLength: 500,
        when: (v) => (v.therapies ?? "").includes(therapy),
      })),
      ...period,
      { name: "complication", label: "合併症", maxLength: 500, width: "half" },
      { name: "contraindication", label: "禁忌・注意事項", maxLength: 500, width: "half" },
      { name: "goal", label: "治療方針・ゴール", type: "textarea", maxLength: 1000 },
      { name: "location", label: "実施場所", placeholder: "例：リハビリ室、ベッドサイド", width: "half" },
      { name: "planEvaluatedOn", label: "計画評価の実施日", type: "date", width: "half" },
      // 外来の加算は、会計依頼で入力する（BR-105）
      ...(scope === "入院" ? ADDITION_FIELDS : []),
      { name: "note", label: "備考" },
    ],
    validate: ({ countedFrom, startDate, endDate, additionFrom, acutePeriods }) => ({
      countedFrom: countedFrom && countedFrom > startDate ? "開始日より後にはできません。" : undefined,
      endDate: endDate && endDate < startDate ? "開始日より前にはできません。" : undefined,
      additionFrom: additionFrom && additionFrom > startDate ? "開始日より後にはできません。" : undefined,
      acutePeriods: acutePeriodError(acutePeriods),
    }),
  },
  食事: {
    fields: ({ data }) => {
      const item = (name: string, category: MealItem["category"]): FormField => ({
        name,
        label: category,
        type: "select",
        options: data.mealItems.filter((m) => m.category === category).map((m) => m.name),
        width: "half",
      });
      return [
        { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
        { name: "startMeal", label: "どの食事から", type: "select", options: MEALS, required: true, width: "half" },
        { name: "endDate", label: "終了日", type: "date", width: "half" },
        {
          name: "endMeal",
          label: "どの食事まで",
          type: "select",
          options: MEALS,
          width: "half",
          when: (v) => !!v.endDate,
        },
        item("therapeutic", "治療食"),
        {
          name: "specialMeal",
          label: "特別食加算",
          type: "select",
          options: ["治療食", "要嚥下調整食"],
          width: "half",
        },
        { name: "specialMealDisease", label: "加算の根拠になる病名", required: true, when: (v) => !!v.specialMeal },
        item("staple", "主食"),
        item("side", "副食"),
        item("tube", "経管食"),
        item("drink", "飲料"),
        { name: "note", label: "注意事項" },
      ];
    },
    validate: ({ therapeutic, specialMeal, staple, side, tube, drink }, { data }) => ({
      // BR-106
      staple: !staple && !side && !tube && !drink ? "主食、副食、経管食、飲料のどれかを選んでください。" : undefined,
      // BR-263
      specialMeal: !specialMeal
        ? undefined
        : tube === ONLY_PRODUCT && !staple && !side
          ? `${ONLY_PRODUCT}だけのときは、加算できません。`
          : specialMeal === "治療食" &&
              !data.mealItems.some((m) => m.category === "治療食" && m.name === therapeutic && m.isSpecialDiet)
            ? "加算の対象になる治療食を選んでください。"
            : undefined,
    }),
  },
  会計依頼: {
    description: "すでに行ったことだけを登録します。",
    fields: ({ data }) => [
      {
        name: "item",
        label: "項目",
        type: "search",
        options: [
          "創傷処置",
          "静脈採血料",
          ...data.medicines.map((medicine) => medicine.name),
          ...data.equipment,
          ...data.nonInsuredServices.map((service) => service.name),
        ],
        placeholder: "診療行為、医薬品、器材、保険外診療の名前で探す",
        required: true,
      },
      { name: "quantity", label: "数量", type: "number", required: true, width: "half" },
      { name: "startDate", label: "実施日", type: "date", required: true, width: "half" },
      { name: "note", label: "補足" },
    ],
    // BR-109
    validate: ({ startDate }, { data }) => ({
      startDate: startDate > data.now.slice(0, 10) ? "未来の日付は登録できません。" : undefined,
    }),
  },
  輸血: {
    description: "登録すると、二人での照合と、開始後の観察を手配するよう知らせます。",
    fields: ({ data }) => [
      {
        name: "product",
        label: "血液製剤",
        type: "select",
        options: data.bloodProducts.map((p) => p.name),
        required: true,
        width: "half",
      },
      { name: "units", label: "単位数", type: "number", unit: "単位", required: true, width: "half" },
      { name: "startDate", label: "予定日", type: "date", required: true, width: "half" },
      { name: "time", label: "予定時刻", type: "time", width: "half" },
      { name: "isEmergency", label: "緊急", type: "check", width: "half" },
      { name: "reason", label: "緊急の理由", required: true, when: (v) => v.isEmergency === YES },
    ],
    // BR-264
    validate: ({ product, units }, { data }) => {
      const perBag = data.bloodProducts.find((p) => p.name === product)?.unitsPerBag;
      return {
        units:
          perBag && units && !(Number(units) > 0 && Number(units) % perBag === 0)
            ? `1 袋が ${perBag} 単位なので、${perBag} の倍数にしてください。`
            : undefined,
      };
    },
  },
};

/** 輸血の単位数から求めた、袋の数と量 */
export function bagsOf({ product, units }: FormValues, data: FakeData) {
  const found = data.bloodProducts.find((p) => p.name === product);
  const bags = found && Number(units) / found.unitsPerBag;
  return bags && Number.isInteger(bags) ? { bags, volume: bags * found.volume } : undefined;
}

/** 標準的算定日数。起算日を 1 日目と数える（BR-237） */
const STANDARD_DAYS: Record<string, number> = {
  心大血管: 150,
  脳血管: 180,
  廃用症候群: 120,
  運動器: 150,
  呼吸器: 90,
};

export function standardLimit({ category, countedFrom }: FormValues) {
  const days = STANDARD_DAYS[category];
  return days && countedFrom ? { days, lastDate: addDays(countedFrom, days - 1) } : undefined;
}

/** 加算の期限を、入力に合わせて示す（UC-041 の手順 4） */
export function additionSummary(values: FormValues) {
  const limits = additionLimits(values);
  if (!limits) return undefined;
  const { base, early, initialAndAcute, holiday } = limits;
  return [
    `早期は ${formatShortDate(early)} まで`,
    `初期と急性期は ${formatShortDate(initialAndAcute)} まで`,
    `休日は ${formatShortDate(holiday)} まで（起算日 ${formatShortDate(base)}）`,
  ].join("、");
}

/** 検査項目を、マスターの分け方で並べる */
function groupTests(data: FakeData) {
  const groupOf = (name: string) => data.labTestItems.find((item) => item.name === name)?.group ?? "その他";
  const groups = [...new Set(data.labTests.map(groupOf))].map((label) => ({
    label,
    options: data.labTests.filter((name) => groupOf(name) === label),
  }));
  return { groups, options: groups.flatMap((group) => group.options) };
}

type OrderInput = { content: OrderContent; startDate?: string; endDate?: string };

/** 入力した値をオーダーにする */
export function toOrder(kind: FormOrderKind, values: FormValues): OrderInput {
  const { startDate, endDate, ...rest } = values;
  if (kind === "注射" && isDone(values)) {
    const on = values.performedAt.slice(0, 10);
    return {
      content: { kind, values: { ...rest, times: formatTime(values.performedAt) } },
      startDate: on,
      endDate: on,
    };
  }
  const dates = { startDate: startDate || undefined, endDate: endDate || undefined };
  if (kind === "検体検査") {
    return { content: { kind, tests: rest.tests.split(SEPARATOR), isUrgent: rest.isUrgent === YES }, ...dates };
  }
  return { content: { kind, values: rest }, ...dates };
}

/** 直すときに、オーダーを入力の値に戻す */
export function toValues(order: Order): FormValues {
  const dates = { startDate: order.startDate ?? "", endDate: order.endDate ?? "" };
  if (order.kind === "処方") return dates;
  if (order.kind === "検体検査") {
    return { ...dates, tests: order.tests.join(SEPARATOR), isUrgent: order.isUrgent ? YES : "" };
  }
  return { ...dates, ...order.values };
}

/** カードと一覧に出す、オーダーの短い内容 */
export function summarizeOrder(order: OrderContent): string {
  switch (order.kind) {
    case "処方":
      return order.rps.flatMap((rp) => rp.items.map((item) => item.medicine.name)).join("、");
    case "検体検査":
      return order.tests.join("、");
    case "注射": {
      const { medicine, dose, mixMedicine, mixDose } = order.values;
      return [`${medicine} ${dose}本`, mixMedicine && `${mixMedicine} ${mixDose}本`].filter(Boolean).join(" ＋ ");
    }
    case "生体検査":
      return order.values.item;
    case "照射":
      return [order.values.equipment, order.values.side, order.values.part].filter(Boolean).join(" ");
    case "リハビリ":
      return `${order.values.category}　${order.values.therapies}`;
    case "食事":
      return [order.values.therapeutic, order.values.staple, order.values.side, order.values.tube, order.values.drink]
        .filter(Boolean)
        .join("、");
    case "会計依頼":
      return `${order.values.item} × ${order.values.quantity}`;
    case "輸血":
      return `${order.values.product}　計 ${order.values.units}単位`;
  }
}

/** 短い内容に入れなかった項目 */
export function orderDetails(order: OrderContent): string[] {
  if (order.kind === "処方") return [];
  if (order.kind === "検体検査") return order.isUrgent ? ["至急"] : [];
  const v = order.values;
  const details = {
    注射: [v.technique, v.speed, v.times, v.interval && `${v.interval}日おき`],
    生体検査: [v.undecided === YES && "日付未定"],
    照射: [
      v.directions,
      v.imageCount && `${v.imageCount}枚`,
      v.condition,
      v.contrastMedicine && `造影 ${v.contrastMedicine} ${v.contrastQuantity}mL`,
      v.contrastMethod,
    ],
    リハビリ: [
      v.diagnosis,
      v.countedFrom && `${v.countedFromKind} ${formatShortDate(v.countedFrom)}`,
      ...THERAPIES.map((therapy) => v[therapy] && `${therapy}：${v[therapy]}`),
      v.complication && `合併症：${v.complication}`,
      v.contraindication && `禁忌・注意：${v.contraindication}`,
      v.goal && `ゴール：${v.goal}`,
      v.location,
      ...parseAcutePeriods(v.acutePeriods).map(
        (p) =>
          `急性期の状態 ${p.state?.[0]}：${formatShortDate(p.startedOn!)}～${p.endedOn ? formatShortDate(p.endedOn) : ""}`,
      ),
    ],
    食事: [
      `${v.startMeal}から`,
      v.endMeal && `${v.endMeal}まで`,
      v.specialMeal && `${v.specialMeal}（${v.specialMealDisease}）`,
    ],
    会計依頼: [],
    輸血: [v.time, v.isEmergency === YES && `緊急：${v.reason}`],
  }[order.kind];
  return [...details, v.note].filter((detail): detail is string => !!detail);
}

const ONE_DAY_KINDS = ["検体検査", "生体検査", "照射", "会計依頼", "輸血"];

export function orderPeriod(order: Order): string {
  if (!order.startDate) return "日付未定";
  if (ONE_DAY_KINDS.includes(order.kind)) return formatShortDate(order.startDate);
  if (!order.endDate) return `${formatShortDate(order.startDate)}～`;
  return `${formatShortDate(order.startDate)}～${formatShortDate(order.endDate)}`;
}

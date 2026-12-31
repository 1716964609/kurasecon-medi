import { SEPARATOR, YES, type FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { SCAN_POINTS } from "@/fake/order-costs";
import { MASTER_SEEDS } from "@/fake/settings";
import {
  BLOOD_KINDS,
  DIAGNOSIS_CLASSES,
  IMAGING_METHODS,
  MEAL_CATEGORIES,
  type BloodProduct,
  type ImagingDevice,
  type ImagingOption,
  type MasterRow,
  type MealItem,
  type Order,
} from "@/fake/types";
import { SINCE, activeRows, flag, mark, overlaps, text, uniqueName, yen } from "./masters";
import type { Master } from "./master-types";

// オーダーで選ぶもののマスター（UC-010）と、オーダーと診療行為の対応（UC-005）

const MEAL_FIELDS = { 治療食: "therapeutic", 主食: "staple", 副食: "side", 経管食: "tube", 飲料: "drink" } as const;

/** 食事の項目の名前を変えると、過去のオーダーの表示も変わる（BR-018、BR-252） */
function renameMeals(orders: Order[], rows: MasterRow[], before: MealItem[]) {
  const renamed = before.flatMap((item) => {
    const name = rows.find((r) => r.id === item.id)?.values.name;
    return name && name !== item.name ? [{ field: MEAL_FIELDS[item.category], from: item.name, to: name }] : [];
  });
  if (renamed.length === 0) return orders;
  return orders.map((order) => {
    if (order.kind !== "食事") return order;
    const values = { ...order.values };
    for (const { field, from, to } of renamed) if (values[field] === from) values[field] = to;
    return { ...order, values };
  });
}

const isPart = (v: FormValues) => v.kind === "部位";
const isScanner = (v: FormValues) => v.method === "CT" || v.method === "MRI";

export const ORDER_ITEM_MASTERS: Master[] = [
  {
    key: "食事の項目",
    note: "名前を変えると、過去の食事オーダーの表示も変わります",
    fields: () => [
      { name: "category", label: "区分", type: "select", options: MEAL_CATEGORIES, required: true, width: "half" },
      { name: "name", label: "名称", required: true, width: "half" },
      {
        name: "isSpecialDiet",
        label: "特別食加算の対象になる治療食",
        type: "check",
        when: (v) => v.category === "治療食",
      },
    ],
    nameOf: (v) => v.name,
    columns: [
      { header: "区分", width: "w-24", cell: (v) => <Badge variant="secondary">{v.category}</Badge> },
      mark("特別食加算", "isSpecialDiet"),
    ],
    load: (data) =>
      data.mealItems.map(({ id, category, name, isSpecialDiet }) => ({
        id,
        values: { category, name, isSpecialDiet: flag(isSpecialDiet), startDate: SINCE },
      })),
    apply: (rows, data) => ({
      mealItems: activeRows(rows, data).map(({ id, values: v }): MealItem => ({
        id,
        category: v.category as MealItem["category"],
        name: v.name,
        isSpecialDiet: v.isSpecialDiet === YES,
      })),
      orders: renameMeals(data.orders, rows, data.mealItems),
    }),
    lockedFields: ["category"],
    validate: (values, others) =>
      uniqueName(
        values,
        others.filter((o) => o.category === values.category),
      ),
  },
  {
    key: "撮影の装置",
    note: "性能によって点数が変わります",
    fields: () => [
      { name: "name", label: "画面に出す名称", required: true, width: "half" },
      { name: "method", label: "撮影の方法", type: "select", options: IMAGING_METHODS, required: true, width: "half" },
      ...(["CT", "MRI"] as const).map(
        (method) =>
          ({
            name: "performance",
            label: "性能",
            type: "select",
            options: Object.keys(SCAN_POINTS[method]),
            required: true,
            width: "half",
            when: (v: FormValues) => v.method === method,
          }) as const,
      ),
      {
        name: "facilityNotation",
        label: "必要な届出の略称",
        required: true,
        width: "half",
        when: (v) => isScanner(v) && !!v.performance && v.performance !== "その他",
      },
      { name: "isDigital", label: "デジタルで撮り、画像を電子媒体に保存する", type: "check" },
    ],
    nameOf: (v) => v.name,
    columns: [
      text("撮影の方法", "method", "w-28"),
      text("性能", "performance", "w-48"),
      text("届出", "facilityNotation", "w-20"),
      mark("デジタル", "isDigital", "w-20"),
    ],
    load: (data) =>
      data.imagingDevices.map(({ id, name, method, performance, isDigital, facilityNotation }) => ({
        id,
        values: {
          name,
          method,
          performance: performance ?? "",
          facilityNotation: facilityNotation ?? "",
          isDigital: flag(isDigital),
          startDate: SINCE,
        },
      })),
    apply: (rows, data) => ({
      imagingDevices: activeRows(rows, data).map(({ id, values: v }): ImagingDevice => ({
        id,
        name: v.name,
        method: v.method as ImagingDevice["method"],
        performance: v.performance || undefined,
        facilityNotation: v.facilityNotation || undefined,
        isDigital: v.isDigital === YES,
      })),
    }),
    lockedFields: ["method"],
    validate: uniqueName,
  },
  {
    key: "撮影の選択肢",
    note: "照射で選ぶ部位、方向、条件です",
    fields: () => [
      {
        name: "kind",
        label: "種類",
        type: "select",
        options: ["部位", "方向", "条件"],
        required: true,
        width: "half",
      },
      { name: "name", label: "名称", required: true, width: "half" },
      {
        name: "method",
        label: "使う撮影の方法（空ならすべて）",
        type: "select",
        options: IMAGING_METHODS,
        width: "half",
      },
      {
        name: "diagnosisClass",
        label: "写真診断の区分",
        type: "select",
        options: DIAGNOSIS_CLASSES,
        required: true,
        width: "half",
        when: isPart,
      },
      { name: "partGroup", label: "同じ部位とみなすまとまり", placeholder: "例：胸部", width: "half", when: isPart },
      { name: "hasLaterality", label: "左右がある", type: "check", width: "half", when: isPart },
    ],
    nameOf: (v) => v.name,
    columns: [
      { header: "種類", width: "w-20", cell: (v) => <Badge variant="secondary">{v.kind}</Badge> },
      text("写真診断の区分", "diagnosisClass", "w-48"),
      text("まとまり", "partGroup", "w-20"),
      mark("左右", "hasLaterality", "w-16"),
    ],
    load: (data) =>
      data.imagingOptions.map(({ id, kind, method, name, diagnosisClass, partGroup, hasLaterality }) => ({
        id,
        values: {
          kind,
          name,
          method: method ?? "",
          diagnosisClass: diagnosisClass ?? "",
          partGroup: partGroup ?? "",
          hasLaterality: flag(hasLaterality),
          startDate: SINCE,
        },
      })),
    apply: (rows, data) => ({
      imagingOptions: activeRows(rows, data).map(({ id, values: v }): ImagingOption => ({
        id,
        kind: v.kind as ImagingOption["kind"],
        name: v.name,
        method: (v.method || undefined) as ImagingOption["method"],
        diagnosisClass: (v.diagnosisClass || undefined) as ImagingOption["diagnosisClass"],
        partGroup: v.partGroup || undefined,
        hasLaterality: v.hasLaterality === YES,
      })),
    }),
    lockedFields: ["kind"],
    validate: (values, others) => ({
      ...uniqueName(
        values,
        others.filter((o) => o.kind === values.kind),
      ),
      ...(values.name?.includes(SEPARATOR) && { name: `「${SEPARATOR}」は使えません。` }),
    }),
  },
  {
    key: "血液製剤",
    note: "容量と薬価は見本です。輸血の費用は、この量から計算します",
    fields: () => [
      { name: "name", label: "院内での名称", required: true, width: "half" },
      { name: "kind", label: "製剤の種類", type: "select", options: BLOOD_KINDS, required: true, width: "half" },
      { name: "unitsPerBag", label: "1 袋の単位数", type: "number", unit: "単位", required: true, width: "half" },
      { name: "volume", label: "1 袋の容量", type: "number", unit: "mL", required: true, width: "half" },
      {
        name: "sourceVolume",
        label: "1 袋の原材料になった血液の量",
        type: "number",
        unit: "mL",
        required: true,
        width: "half",
      },
      { name: "price", label: "1 袋の薬価", type: "number", unit: "円", required: true, width: "half" },
    ],
    nameOf: (v) => v.name,
    columns: [
      text("種類", "kind", "w-24"),
      { header: "単位数", width: "w-16", align: "right", cell: (v) => v.unitsPerBag },
      { header: "容量", width: "w-18", align: "right", cell: (v) => `${v.volume}mL` },
      { header: "原材料の血液", width: "w-24", align: "right", cell: (v) => `${v.sourceVolume}mL` },
      { header: "薬価", width: "w-20", align: "right", cell: (v) => yen(v.price) },
    ],
    load: (data) =>
      data.bloodProducts.map(({ id, name, kind, unitsPerBag, volume, sourceVolume, price }) => ({
        id,
        values: {
          name,
          kind,
          unitsPerBag: String(unitsPerBag),
          volume: String(volume),
          sourceVolume: String(sourceVolume),
          price: String(price),
          startDate: SINCE,
        },
      })),
    apply: (rows, data) => ({
      bloodProducts: activeRows(rows, data).map(({ id, values: v }): BloodProduct => ({
        id,
        name: v.name,
        kind: v.kind as BloodProduct["kind"],
        unitsPerBag: Number(v.unitsPerBag),
        volume: Number(v.volume),
        sourceVolume: Number(v.sourceVolume),
        price: Number(v.price),
      })),
    }),
    validate: (values, others) => ({
      unitsPerBag: Number(values.unitsPerBag) < 1 ? "1 単位以上にしてください。" : undefined,
      volume: Number(values.volume) < 1 ? "1 mL 以上にしてください。" : undefined,
      sourceVolume: Number(values.sourceVolume) < 1 ? "1 mL 以上にしてください。" : undefined,
      ...uniqueName(values, others),
    }),
  },
];

// ---- S31 のうち、オーダーと診療行為の対応（BR-265）

/** 条件に使える名前（docs/score-references.md の第 2 節） */
const CONDITION_NAMES: Record<string, string[]> = {
  照射: ["撮影の方法", "部位の区分", "デジタル", "装置の性能", "造影", "造影の方法", "施設基準"],
  輸血: ["製剤の種類", "施設基準"],
};

function conditionError(kind: string, condition = "") {
  const wrong = condition
    .split("\n")
    .filter((line) => line.trim())
    .find((line) => {
      const [name, value] = line.split("=");
      return !value?.trim() || !CONDITION_NAMES[kind]?.includes(name.trim());
    });
  return wrong && `「${wrong}」は使えません。使える名前：${CONDITION_NAMES[kind]?.join("、")}`;
}

export const ORDER_COST_RULE_MASTER: Master = {
  key: "オーダーとの対応",
  note: "どの内容のオーダーなら、どの行為をいくつ算定するか。「準備中」の版に入ります",
  fields: () => [
    { name: "kind", label: "オーダー", type: "select", options: ["照射", "輸血"], required: true, width: "half" },
    { name: "procedure", label: "算定する行為", required: true, width: "half" },
    {
      name: "condition",
      label: "当てはまる条件（1 行に一つ）",
      type: "textarea",
      placeholder: "例：撮影の方法=CT",
      required: true,
    },
    {
      name: "role",
      label: "費用の中での役割",
      type: "select",
      options: [
        "透視診断",
        "写真診断",
        "撮影",
        "造影剤注入手技",
        "造影剤使用加算",
        "電子画像管理加算",
        "コンピューター断層診断",
        "輸血料",
      ],
      required: true,
      width: "half",
    },
    {
      name: "basis",
      label: "数量の求め方",
      type: "select",
      options: ["1回", "枚数", "輸血量の最初の200mL", "輸血量の残り"],
      required: true,
      width: "half",
    },
    { name: "source", label: "根拠（区分番号、通知の項目）", required: true },
  ],
  nameHeader: "算定する行為",
  nameOf: (v) => v.procedure,
  columns: [
    { header: "オーダー", width: "w-20", cell: (v) => <Badge variant="secondary">{v.kind}</Badge> },
    { header: "条件", width: "w-1/4", wrap: true, cell: (v) => v.condition.replaceAll("\n", "、") },
    { header: "数量", width: "w-24", wrap: true, cell: (v) => v.basis },
    text("根拠", "source", "w-24"),
  ],
  load: () => MASTER_SEEDS.オーダーとの対応,
  validate: (values, others) => ({
    condition: conditionError(values.kind, values.condition),
    procedure: others.some(
      (o) => o.procedure === values.procedure && o.condition === values.condition && overlaps(o, values),
    )
      ? "同じ対応が、同じ期間にあります。"
      : undefined,
  }),
};

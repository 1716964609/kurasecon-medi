import { YES, type FormField, type FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import type { FakeData } from "@/fake/data";
import { MASTER_SEEDS } from "@/fake/settings";
import type { MasterRow, MeasurementItem, NonInsuredService } from "@/fake/types";
import { formatNumber, formatYen } from "@/lib/money";
import { isActiveOn, type Master, type MasterColumn } from "./master-types";

export const SINCE = "2024-04-01";
const seed = (key: string) => () => MASTER_SEEDS[key] ?? [];
export const flag = (value: boolean | undefined) => (value ? YES : "");
export const yen = (value: string | undefined) => (value ? formatYen(Number(value)) : "―");
export const text = (header: string, name: string, width: string): MasterColumn => ({
  header,
  width,
  cell: (v) => v[name] || "―",
});
export const mark = (header: string, name: string, width = "w-28"): MasterColumn => ({
  header,
  width,
  cell: (v) => (v[name] === YES ? "はい" : "―"),
});

/** 名前だけのマスター。使っている画面には、今日使えるものだけを渡す */
function nameMaster(
  key: string,
  target: "departments" | "visitPurposes" | "paymentMethods",
  extra?: Partial<Pick<Master, "fields" | "columns">>,
): Master {
  return {
    key,
    fields: (data) => [{ name: "name", label: "名称", required: true }, ...(extra?.fields?.(data) ?? [])],
    nameOf: (v) => v.name,
    columns: extra?.columns ?? [],
    load: (data) => data[target].map((name, index) => ({ id: String(index + 1), values: { name, startDate: SINCE } })),
    apply: (rows, data) => ({ [target]: activeNames(rows, data) }),
    validate: uniqueName,
  };
}

/** 今日使えるもの */
export const activeRows = (rows: MasterRow[], data: FakeData) =>
  rows.filter((r) => isActiveOn(r.values, data.now.slice(0, 10)));
const activeNames = (rows: MasterRow[], data: FakeData) => activeRows(rows, data).map((r) => r.values.name);

export function overlaps(a: FormValues, b: FormValues) {
  return (!b.endDate || a.startDate <= b.endDate) && (!a.endDate || a.endDate >= b.startDate);
}

/** 同じ名前を、重なる期間で二つ作らない */
export function uniqueName(values: FormValues, others: FormValues[]) {
  return {
    name: others.some((o) => o.name === values.name && overlaps(o, values))
      ? "同じ名前のものが、同じ期間にあります。"
      : undefined,
  };
}

// ---- S28 施設

const WARD_TYPES = ["一般", "療養", "地域包括ケア", "回復期リハ", "障害者施設等", "緩和ケア", "精神", "その他"];

export const WARD_MASTER: Master = {
  key: "病棟",
  fields: () => [
    { name: "name", label: "病棟名", required: true, width: "half" },
    { name: "type", label: "病棟の種別", type: "select", options: WARD_TYPES, required: true, width: "half" },
    { name: "isCommunityCare", label: "地域包括ケアの対象", type: "check", width: "half" },
    { name: "isDpc", label: "DPC の対象", type: "check", width: "half" },
  ],
  nameOf: (v) => v.name,
  columns: [text("種別", "type", "w-32"), mark("DPC", "isDpc", "w-20"), mark("地域包括ケア", "isCommunityCare")],
  load: (data) =>
    data.wards.map((w) => ({
      id: w.id,
      values: { name: w.name, type: w.type, isDpc: flag(w.isDpc), startDate: SINCE },
    })),
  apply: (rows, data) => ({
    wards: activeRows(rows, data).map(({ id, values: v }) => ({
      id,
      name: v.name,
      type: v.type,
      isDpc: v.isDpc === YES,
    })),
  }),
  validate: uniqueName,
};

export const ROOM_MASTER: Master = {
  key: "病室",
  note: "終了日を入れると、その後は患者を入れられません",
  fields: (data) => [
    {
      name: "ward",
      label: "病棟",
      type: "select",
      options: data.wards.map((w) => w.name),
      required: true,
      width: "half",
    },
    { name: "name", label: "病室名", required: true, width: "half" },
    { name: "beds", label: "病床数", type: "number", unit: "床", required: true, width: "half" },
    { name: "extraCharge", label: "室料差額（1 日、税込）", type: "number", unit: "円", width: "half" },
    { name: "note", label: "備考" },
  ],
  nameHeader: "病室",
  nameOf: (v) => v.name,
  columns: [
    text("病棟", "ward", "w-32"),
    { header: "病床数", width: "w-20", align: "right", cell: (v) => v.beds },
    {
      header: "差額",
      width: "w-28",
      align: "right",
      cell: (v) => (Number(v.extraCharge) > 0 ? yen(v.extraCharge) : "―"),
    },
  ],
  load: (data) =>
    data.rooms.map((r) => ({
      id: r.id,
      values: {
        ward: data.wards.find((w) => w.id === r.wardId)?.name ?? "",
        name: r.name,
        beds: String(r.beds),
        extraCharge: String(r.extraCharge || ""),
        startDate: SINCE,
      },
    })),
  apply: (rows, data) => ({
    rooms: activeRows(rows, data).flatMap(({ id, values: v }) => {
      const ward = data.wards.find((w) => w.name === v.ward);
      return ward
        ? [{ id, wardId: ward.id, name: v.name, beds: Number(v.beds), extraCharge: Number(v.extraCharge || 0) }]
        : [];
    }),
  }),
  validate: (values, others) => ({
    beds: Number(values.beds) < 1 ? "1 床以上にしてください。" : undefined,
    ...uniqueName(
      values,
      others.filter((o) => o.ward === values.ward),
    ),
  }),
};

// ---- S31 算定ルール

const RULE_TYPES = [
  "加算",
  "包括",
  "背反",
  "算定回数",
  "施設基準",
  "病名",
  "年齢",
  "読み替え",
  "準用",
  "割合",
  "時間帯",
  "主たるもの",
  "建物の人数",
];
const when =
  (...types: string[]) =>
  (v: FormValues) =>
    types.includes(v.type);

export const RULE_MASTER: Master = {
  key: "算定ルール",
  note: "「準備中」の版に入ります。根拠を必ず残します",
  fields: () => [
    { name: "type", label: "種類", type: "select", options: RULE_TYPES, required: true, width: "half" },
    { name: "target", label: "対象の行為", required: true, width: "half" },
    {
      name: "counterpart",
      label: "前提になる行為、または相手の行為",
      required: true,
      when: when("加算", "包括", "背反", "読み替え", "準用", "主たるもの"),
    },
    { name: "standard", label: "必要な施設基準", required: true, when: when("施設基準") },
    { name: "disease", label: "必要な病名", required: true, when: when("病名") },
    {
      name: "unit",
      label: "回数の単位",
      type: "select",
      options: ["日", "週", "月", "入院中", "一連"],
      required: true,
      width: "third",
      when: when("算定回数"),
    },
    { name: "max", label: "上限", type: "number", unit: "回", required: true, width: "third", when: when("算定回数") },
    {
      name: "range",
      label: "合計する範囲",
      type: "select",
      options: ["外来のみ", "入院のみ", "入外通算", "診療科ごと"],
      required: true,
      width: "third",
      when: when("算定回数"),
    },
    { name: "minAge", label: "年齢の下限", type: "number", unit: "歳", width: "half", when: when("年齢") },
    { name: "maxAge", label: "年齢の上限", type: "number", unit: "歳", width: "half", when: when("年齢") },
    { name: "rate", label: "割合", type: "number", unit: "%", required: true, when: when("割合") },
    {
      name: "timeBand",
      label: "時間帯",
      type: "select",
      options: ["時間外", "休日", "深夜", "夜間・早朝"],
      required: true,
      when: when("時間帯"),
    },
    { name: "people", label: "建物の人数", required: true, placeholder: "例：10 人以上", when: when("建物の人数") },
    { name: "condition", label: "そのほかの条件" },
    {
      name: "basisDate",
      label: "どの日で新旧を決めるか",
      type: "select",
      options: ["診療日", "入院日", "開始日", "手術日"],
      required: true,
      width: "half",
    },
    { name: "source", label: "根拠（告示、通知の番号）", required: true, width: "half" },
    { name: "needsRecord", label: "診療録への記載が必要", type: "check", width: "half" },
    { name: "needsDocument", label: "計画書か同意書が必要", type: "check", width: "half" },
  ],
  nameHeader: "対象の行為",
  nameOf: (v) => v.target,
  columns: [
    { header: "種類", width: "w-24", cell: (v) => <Badge variant="secondary">{v.type}</Badge> },
    { header: "条件", width: "w-1/4", wrap: true, cell: ruleSummary },
    text("基準の日", "basisDate", "w-20"),
    text("根拠", "source", "w-24"),
  ],
  load: seed("算定ルール"),
  validate: (values, others) => {
    const isSame = (o: FormValues) => o.target === values.target && overlaps(o, values);
    const isDuplicated = others.some(
      (o) => isSame(o) && o.type === values.type && (o.counterpart ?? "") === (values.counterpart ?? ""),
    );
    // 一緒に算定する決まりと、一緒に算定できない決まりが、同じ相手に付いていないか
    const contradicts = others.some(
      (o) =>
        isSame(o) &&
        o.counterpart === values.counterpart &&
        ((o.type === "加算" && values.type === "背反") || (o.type === "背反" && values.type === "加算")),
    );
    return {
      target: isDuplicated ? "同じルールが、同じ期間にあります。" : undefined,
      counterpart: contradicts ? "「加算」と「背反」が矛盾しています。" : undefined,
    };
  },
};

function ruleSummary(v: FormValues) {
  const main: Record<string, string> = {
    算定回数: `${v.unit}に ${v.max} 回まで（${v.range}）`,
    施設基準: v.standard,
    病名: v.disease,
    年齢: `${v.minAge ? `${v.minAge}歳以上` : ""}${v.maxAge ? `${v.maxAge}歳以下` : ""}`,
    割合: `${v.rate}%`,
    時間帯: v.timeBand,
    建物の人数: v.people,
  };
  return [main[v.type] ?? v.counterpart, v.condition].filter(Boolean).join("　");
}

// ---- S32 自己負担と公費

const samePeriodKey =
  (...names: string[]) =>
  (next: FormValues, current: FormValues) =>
    names.every((name) => next[name] === current[name]);

function noOverlap(...names: string[]) {
  return (values: FormValues, others: FormValues[]) => ({
    // 前のものより後から始まるときは、前のものを自動で終わらせるので、重なりとしない
    startDate: others.some(
      (o) => names.every((n) => o[n] === values[n]) && overlaps(o, values) && o.startDate >= values.startDate,
    )
      ? "同じ内容のものと、期間が重なっています。"
      : undefined,
  });
}

export const COPAYMENT_MASTERS: Master[] = [
  {
    key: "限度額",
    note: "区分ウ以外は、まだ入れていません",
    fields: () => [
      { name: "age", label: "年齢", type: "select", options: ["70歳未満", "70歳以上"], required: true, width: "half" },
      { name: "category", label: "所得区分", required: true, width: "half" },
      { name: "fixed", label: "定額の部分", type: "number", unit: "円", required: true, width: "half" },
      { name: "threshold", label: "1% を足し始める医療費", type: "number", unit: "円", width: "half" },
      { name: "frequent", label: "多数回該当の額", type: "number", unit: "円", width: "half" },
    ],
    nameOf: (v) => v.category,
    columns: [
      text("年齢", "age", "w-24"),
      {
        header: "上限",
        width: "w-1/3",
        cell: (v) => `${yen(v.fixed)}${v.threshold ? ` ＋（医療費 − ${yen(v.threshold)}）× 1%` : ""}`,
      },
      { header: "多数回該当", width: "w-28", align: "right", cell: (v) => yen(v.frequent) },
    ],
    load: seed("限度額"),
    validate: noOverlap("age", "category"),
    supersedes: samePeriodKey("age", "category"),
  },
  {
    key: "食事",
    fields: () => [
      {
        name: "type",
        label: "種類",
        type: "select",
        options: [
          "食事（Ⅰ）",
          "食事（Ⅰ）流動食のみ",
          "食事（Ⅱ）",
          "食事（Ⅱ）流動食のみ",
          "特別食",
          "食堂",
          "温度・照明・給水",
        ],
        required: true,
        width: "half",
      },
      { name: "category", label: "負担区分", required: true, width: "half" },
      { name: "amount", label: "金額（1 食）", type: "number", unit: "円", required: true },
    ],
    nameHeader: "種類",
    nameOf: (v) => v.type,
    columns: [
      text("負担区分", "category", "w-32"),
      { header: "金額", width: "w-28", align: "right", cell: (v) => yen(v.amount) },
    ],
    load: seed("食事"),
    validate: noOverlap("type", "category"),
    supersedes: samePeriodKey("type", "category"),
  },
  {
    key: "OTC 類似薬",
    note: "対象薬の印と薬価は見本です",
    fields: (data) => [
      { name: "medicine", label: "医薬品", type: "search", options: data.medicines.map((m) => m.name), required: true },
      { name: "excludesPregnant", label: "妊婦を除く", type: "check", width: "half" },
      { name: "excludesNursing", label: "授乳婦を除く", type: "check", width: "half" },
      { name: "indication", label: "OTC にない効能", width: "half" },
      { name: "disease", label: "その効能に当たる病名", width: "half", when: (v) => !!v.indication },
    ],
    nameHeader: "医薬品",
    nameOf: (v) => v.medicine,
    columns: [
      { header: "薬価の 4 分の 1", width: "w-32", align: "right", cell: (v) => (v.quarter ? `${v.quarter}円` : "―") },
      mark("妊婦を除く", "excludesPregnant", "w-24"),
      mark("授乳婦を除く", "excludesNursing"),
      text("OTC にない効能", "indication", "w-1/5"),
    ],
    load: (data) =>
      data.medicines
        .filter((m) => m.isOtcSimilar)
        .map((m) => ({
          id: m.id,
          values: {
            medicine: m.name,
            quarter: String(m.price / 4),
            excludesPregnant: flag(m.excludesPregnant),
            excludesNursing: flag(m.excludesNursing),
            startDate: "2027-03-01",
          },
        })),
    apply: (rows, data) => {
      const active = activeRows(rows, data);
      return {
        medicines: data.medicines.map((m) => {
          const values = active.find((r) => r.values.medicine === m.name)?.values;
          return {
            ...m,
            isOtcSimilar: values !== undefined,
            excludesPregnant: values?.excludesPregnant === YES,
            excludesNursing: values?.excludesNursing === YES,
          };
        }),
      };
    },
    validate: (values, others) => ({
      medicine: others.some((o) => o.medicine === values.medicine && overlaps(o, values))
        ? "もう登録されています。"
        : undefined,
    }),
  },
  {
    key: "長期収載品",
    fields: () => [
      { name: "name", label: "先発品", required: true },
      { name: "genericMax", label: "後発品の最高価", type: "number", unit: "円", required: true, width: "third" },
      { name: "half", label: "差額の 2 分の 1", type: "number", unit: "円", required: true, width: "third" },
      { name: "price", label: "保険の計算に使う価格", type: "number", unit: "円", required: true, width: "third" },
    ],
    nameHeader: "先発品",
    nameOf: (v) => v.name,
    columns: [
      { header: "後発品の最高価", width: "w-32", align: "right", cell: (v) => `${v.genericMax}円` },
      { header: "差額の 2 分の 1", width: "w-32", align: "right", cell: (v) => `${v.half}円` },
    ],
    load: seed("長期収載品"),
    supersedes: samePeriodKey("name"),
    validate: noOverlap("name"),
  },
  {
    key: "公費制度",
    note: "使う患者が来たときに登録します",
    fields: () => [
      { name: "number", label: "法別番号", required: true, width: "third" },
      { name: "name", label: "制度名", required: true, width: "third" },
      { name: "operator", label: "運営者（国、都道府県、市区町村）", required: true, width: "third" },
      {
        name: "scope",
        label: "対象",
        type: "select",
        options: ["外来と入院", "外来", "入院"],
        required: true,
        width: "half",
      },
      {
        name: "meal",
        label: "食事費の助成",
        type: "select",
        options: ["有", "無", "半額"],
        required: true,
        width: "half",
      },
      { name: "usesTicket", label: "上限額管理票を使う", type: "check", width: "third" },
      { name: "isRefund", label: "償還払い", type: "check", width: "third" },
      { name: "onClaim", label: "レセプトに載せる", type: "check", width: "third" },
    ],
    nameHeader: "制度",
    nameOf: (v) => `${v.number} ${v.name}`,
    columns: [text("運営者", "operator", "w-28"), text("対象", "scope", "w-28"), text("食事費", "meal", "w-20")],
    load: seed("公費制度"),
    validate: noOverlap("number", "name"),
    supersedes: samePeriodKey("number", "name"),
  },
  {
    key: "公費の負担ルール",
    note: "時間内と時間外で違うときは、1 件ずつ登録します",
    fields: (data) => [
      {
        name: "program",
        label: "制度",
        type: "select",
        options: (data.masters.公費制度 ?? MASTER_SEEDS.公費制度).map((r) => `${r.values.number} ${r.values.name}`),
        required: true,
      },
      {
        name: "scope",
        label: "入外",
        type: "select",
        options: ["外来", "入院", "入外通算"],
        required: true,
        width: "half",
      },
      { name: "category", label: "所得区分", width: "half" },
      {
        name: "method",
        label: "計算方法",
        type: "select",
        options: ["負担なし", "月上限", "日上限", "初診時のみ", "月初回のみ", "定率と上限", "医療費の分数"],
        required: true,
        width: "half",
      },
      {
        name: "timeBand",
        label: "適用する時間",
        type: "select",
        options: ["常に", "時間内のみ", "時間外のみ"],
        required: true,
        width: "half",
      },
      {
        name: "rate",
        label: "負担割合",
        type: "select",
        options: ["1", "2", "3"],
        required: true,
        width: "third",
        when: (v) => v.method === "定率と上限",
      },
      {
        name: "dayMax",
        label: "1 日の上限",
        type: "number",
        unit: "円",
        required: true,
        width: "third",
        when: (v) => v.method === "日上限",
      },
      {
        name: "monthMax",
        label: "1 か月の上限",
        type: "number",
        unit: "円",
        required: true,
        width: "third",
        when: (v) => v.method === "月上限" || v.method === "定率と上限",
      },
      {
        name: "maxDays",
        label: "1 か月に徴収する日数",
        type: "number",
        unit: "日",
        width: "third",
        when: (v) => v.method === "日上限",
      },
      {
        name: "fraction",
        label: "医療費の何分の一か",
        type: "number",
        required: true,
        width: "third",
        when: (v) => v.method === "医療費の分数",
      },
      {
        name: "rounding",
        label: "窓口での端数処理",
        type: "select",
        options: ["10円未満四捨五入", "1円未満四捨五入", "なし"],
        required: true,
        width: "half",
      },
    ],
    nameHeader: "制度",
    nameOf: (v) => v.program,
    columns: [
      text("入外", "scope", "w-24"),
      {
        header: "負担",
        width: "w-1/4",
        cell: (v) =>
          [
            v.method,
            v.rate && `${v.rate}割`,
            v.dayMax && `1 日 ${yen(v.dayMax)}`,
            v.monthMax && `月 ${yen(v.monthMax)}`,
          ]
            .filter(Boolean)
            .join("　"),
      },
      text("時間", "timeBand", "w-24"),
    ],
    load: seed("公費の負担ルール"),
    validate: noOverlap("program", "scope", "category", "timeBand"),
    supersedes: samePeriodKey("program", "scope", "category", "timeBand"),
  },
];

// ---- S33 院内マスター

const DOSAGE_FORMS = ["内用", "外用"];

export const HOSPITAL_MASTERS: Master[] = [
  {
    key: "採用薬",
    canImport: true,
    fields: () => [
      { name: "name", label: "国のマスターの名称", required: true },
      { name: "localName", label: "院内での名称", width: "half" },
      { name: "kana", label: "検索用の読み", width: "half" },
      { name: "dosageForm", label: "剤形", type: "select", options: DOSAGE_FORMS, required: true, width: "half" },
      { name: "unit", label: "院内の単位", required: true, width: "half" },
    ],
    nameOf: (v) => v.localName || v.name,
    columns: [text("剤形", "dosageForm", "w-20"), text("単位", "unit", "w-20")],
    load: (data) =>
      data.medicines.map((m) => ({
        id: m.id,
        values: { name: m.name, dosageForm: m.dosageForm, unit: m.unit, startDate: SINCE },
      })),
    // 今日使える薬だけが、処方の検索に出る
    apply: (rows, data) => ({
      medicines: activeRows(rows, data).map(({ id, values: v }) => ({
        defaultDose: 1,
        price: 10,
        isOtcSimilar: false,
        ...data.medicines.find((m) => m.id === id),
        id,
        name: v.localName || v.name,
        dosageForm: v.dosageForm as "内用",
        unit: v.unit,
      })),
    }),
    validate: uniqueName,
  },
  {
    key: "用法",
    canImport: true,
    fields: () => [
      { name: "name", label: "用法", required: true },
      { name: "dosageForm", label: "剤形", type: "select", options: DOSAGE_FORMS, required: true, width: "half" },
      { name: "isAsNeeded", label: "頓用", type: "check", width: "half" },
    ],
    nameOf: (v) => v.name,
    columns: [text("剤形", "dosageForm", "w-20"), mark("頓用", "isAsNeeded", "w-20")],
    load: (data) =>
      data.usages.map((u, index) => ({
        id: String(index + 1),
        values: { name: u.name, dosageForm: u.dosageForm, isAsNeeded: flag(u.isAsNeeded), startDate: SINCE },
      })),
    apply: (rows, data) => ({
      usages: activeRows(rows, data).map(({ values: v }) => ({
        name: v.name,
        dosageForm: v.dosageForm as "内用",
        isAsNeeded: v.isAsNeeded === YES,
      })),
    }),
    validate: uniqueName,
  },
  {
    key: "保険外診療",
    canImport: true,
    note: "同意が要るものは、同意書がないと請求できません",
    fields: () => [
      { name: "name", label: "名称", required: true, width: "half" },
      { name: "category", label: "分類", required: true, width: "half" },
      { name: "amount", label: "税込金額", type: "number", unit: "円", required: true, width: "half" },
      { name: "taxRate", label: "税率", type: "select", options: ["0", "8", "10"], required: true, width: "half" },
      { name: "needsConsent", label: "文書による同意が必要", type: "check", width: "half" },
      { name: "isPosted", label: "院内とウェブサイトに掲示済み", type: "check", width: "half" },
    ],
    nameOf: (v) => v.name,
    columns: [
      text("分類", "category", "w-24"),
      { header: "金額", width: "w-24", align: "right", cell: (v) => yen(v.amount) },
      { header: "税率", width: "w-16", align: "right", cell: (v) => `${v.taxRate}%` },
      mark("同意", "needsConsent", "w-16"),
    ],
    load: (data) =>
      data.nonInsuredServices.map((s) => ({
        id: s.id,
        values: {
          name: s.name,
          category: s.category,
          amount: String(s.amount),
          taxRate: String(s.taxRate),
          needsConsent: flag(s.needsConsent),
          isPosted: YES,
          startDate: SINCE,
        },
      })),
    apply: (rows, data) => ({
      nonInsuredServices: activeRows(rows, data).map(({ id, values: v }) => ({
        id,
        name: v.name,
        category: v.category,
        amount: Number(v.amount),
        taxRate: Number(v.taxRate) as NonInsuredService["taxRate"],
        needsConsent: v.needsConsent === YES,
      })),
    }),
    validate: uniqueName,
  },
  nameMaster("診療科", "departments"),
  nameMaster("来院目的", "visitPurposes"),
  nameMaster("支払方法", "paymentMethods", {
    fields: () => [
      { name: "isOutpatientDefault", label: "外来の初期値にする", type: "check", width: "half" },
      { name: "isInpatientDefault", label: "入院の初期値にする", type: "check", width: "half" },
    ],
    columns: [mark("外来の初期値", "isOutpatientDefault"), mark("入院の初期値", "isInpatientDefault")],
  }),
];

// ---- S34 検査項目

const toRange = (low?: string, high?: string) => ({
  low: low ? Number(low) : undefined,
  high: high ? Number(high) : undefined,
});
const isReversed = (low?: string, high?: string) =>
  low && high && Number(low) >= Number(high) ? "下限より大きくしてください。" : undefined;
const rangeText = (low?: string, high?: string) => (low || high ? `${low ?? ""}～${high ?? ""}` : "―");

export const LAB_TEST_MASTER: Master = {
  key: "検査項目",
  note: "名前が変わるときは、古い項目を終わらせて複製します",
  fields: (data) => [
    { name: "name", label: "検査の名称", required: true, width: "half" },
    { name: "kana", label: "読み", width: "half" },
    { name: "jlac10", label: "JLAC10", placeholder: "17 桁", width: "half" },
    { name: "parent", label: "親項目", type: "select", options: data.labTests, width: "half" },
    { name: "place", label: "院内か院外か", type: "select", options: ["院内", "院外"], required: true, width: "half" },
    { name: "agency", label: "検査機関", required: true, width: "half", when: (v) => v.place === "院外" },
    { name: "procedure", label: "診療行為（空なら請求しない）", width: "half" },
    { name: "group", label: "オーダーでの分け方", required: true, width: "half" },
    { name: "resultCategory", label: "結果の分類（空なら未分類）", width: "half" },
    { name: "unit", label: "結果の単位", width: "half" },
    // BR-240
    { name: "maleLow", label: "基準値の下限（男性）", type: "number", width: "half" },
    { name: "maleHigh", label: "基準値の上限（男性）", type: "number", width: "half" },
    { name: "femaleLow", label: "基準値の下限（女性）", type: "number", width: "half" },
    { name: "femaleHigh", label: "基準値の上限（女性）", type: "number", width: "half" },
    { name: "canOrder", label: "オーダーできる", type: "check", width: "half" },
  ],
  nameOf: (v) => v.name,
  columns: [
    text("親項目", "parent", "w-24"),
    text("結果の分類", "resultCategory", "w-28"),
    {
      header: "基準値（男性／女性）",
      width: "w-56",
      cell: (v) =>
        rangeText(v.maleLow, v.maleHigh) === rangeText(v.femaleLow, v.femaleHigh)
          ? `${rangeText(v.maleLow, v.maleHigh)} ${v.unit ?? ""}`
          : `${rangeText(v.maleLow, v.maleHigh)}／${rangeText(v.femaleLow, v.femaleHigh)} ${v.unit}`,
    },
    text("場所", "place", "w-16"),
    { header: "請求", width: "w-20", cell: (v) => (v.procedure ? "する" : "しない") },
    mark("オーダー", "canOrder", "w-20"),
  ],
  load: (data) =>
    data.labTestItems.map((item, index) => ({
      id: String(index + 1),
      values: {
        name: item.name,
        // 見本の番号
        jlac10: String(index + 1).padStart(17, "0"),
        place: "院内",
        group: item.group,
        parent: item.parent ?? "",
        resultCategory: item.resultCategory ?? "",
        unit: item.unit ?? "",
        maleLow: String(item.range?.男.low ?? ""),
        maleHigh: String(item.range?.男.high ?? ""),
        femaleLow: String(item.range?.女.low ?? ""),
        femaleHigh: String(item.range?.女.high ?? ""),
        // 子項目は、親項目の費用だけを計算する（BR-099）
        procedure: item.parent ? "" : `見本 ${item.name}`,
        canOrder: flag(data.labTests.includes(item.name)),
        startDate: SINCE,
      },
    })),
  apply: (rows, data) => ({
    labTests: activeNames(
      rows.filter((r) => r.values.canOrder === YES),
      data,
    ),
    labTestItems: activeRows(rows, data).map(({ values: v }) => ({
      name: v.name,
      group: v.group,
      parent: v.parent || undefined,
      resultCategory: v.resultCategory || undefined,
      unit: v.unit || undefined,
      range:
        v.maleLow || v.maleHigh || v.femaleLow || v.femaleHigh
          ? { 男: toRange(v.maleLow, v.maleHigh), 女: toRange(v.femaleLow, v.femaleHigh) }
          : undefined,
    })),
  }),
  // 検査機関は、登録したあとは変えられない（BR-020）
  lockedFields: ["place", "agency"],
  validate: (values, others) => ({
    jlac10: values.jlac10 && !/^[0-9A-Z]{17}$/.test(values.jlac10) ? "JLAC10 は 17 桁です。" : undefined,
    parent: values.parent && values.parent === values.name ? "自分を親にはできません。" : undefined,
    maleHigh: isReversed(values.maleLow, values.maleHigh),
    femaleHigh: isReversed(values.femaleLow, values.femaleHigh),
    ...uniqueName(values, others),
  }),
};

// ---- S35 のうちテンプレート

export const TEMPLATE_MASTER: Master = {
  key: "記録のテンプレート",
  hasNoPeriod: true,
  fields: (data) => [
    { name: "type", label: "記録の分類", type: "select", options: data.recordTypes, required: true, width: "half" },
    { name: "name", label: "名称", required: true, width: "half" },
    { name: "content", label: "内容", type: "textarea", required: true },
  ],
  nameOf: (v) => v.name,
  columns: [
    text("分類", "type", "w-28"),
    {
      header: "内容",
      width: "w-1/2",
      cell: (v) => <span className="block truncate">{v.content.replaceAll("\n", " ")}</span>,
    },
  ],
  load: (data) =>
    data.recordTemplates.map((t) => ({ id: t.id, values: { type: t.type, name: t.name, content: t.content } })),
  apply: (rows) => ({
    recordTemplates: rows.map(({ id, values: v }) => ({ id, type: v.type, name: v.name, content: v.content })),
  }),
};

// ---- S37 記録とデータの項目

/** 変えることも消すこともできない分類（BR-061） */
const FIXED_TYPES = ["入院", "看護", "リハビリ", "手術"];

export const RECORD_MASTERS: Master[] = [
  {
    key: "記録の分類",
    hasNoPeriod: true,
    note: "入院、看護、リハビリ、手術は変えられません",
    fields: () => [{ name: "name", label: "名称", required: true }],
    nameOf: (v) => v.name,
    columns: [
      {
        header: "種類",
        width: "w-32",
        cell: (v) => (FIXED_TYPES.includes(v.name) ? <Badge variant="secondary">固定</Badge> : "院内で追加"),
      },
    ],
    load: (data) => data.recordTypes.map((name, index) => ({ id: String(index + 1), values: { name } })),
    apply: (rows) => ({ recordTypes: rows.map((r) => r.values.name) }),
    validate: uniqueNameOnly,
    protect: ({ values }, data) =>
      FIXED_TYPES.includes(values.name)
        ? "固定の分類です"
        : data.records.some((r) => r.type === values.name)
          ? "この分類の記録があります"
          : undefined,
  },
  {
    key: "数値と評価の項目",
    hasNoPeriod: true,
    note: "入力形式と選択肢は変えられません。廃止して、新しく作ります",
    fields: () => [
      { name: "category", label: "分類", required: true, width: "half" },
      { name: "name", label: "項目名", required: true, width: "half" },
      {
        name: "inputType",
        label: "入力形式",
        type: "select",
        options: ["数字", "文字", "単一選択", "合計"],
        required: true,
        width: "half",
      },
      ...numberFields(),
      {
        name: "options",
        label: "選択肢と点数（例：ない=0、ある=2）",
        required: true,
        when: (v) => v.inputType === "単一選択",
      },
      { name: "isRetired", label: "廃止する（以後は入力しない）", type: "check" },
    ],
    nameHeader: "項目",
    nameOf: (v) => v.name,
    columns: [
      text("分類", "category", "w-36"),
      text("入力形式", "inputType", "w-24"),
      { header: "正常範囲（成人）", width: "w-36", cell: (v) => (v.low ? `${v.low}～${v.high} ${v.unit}` : "―") },
      {
        header: "状態",
        width: "w-20",
        cell: (v) => (v.isRetired === YES ? <Badge variant="outline">廃止</Badge> : "使用中"),
      },
    ],
    load: (data) => data.measurementItems.map((item) => ({ id: item.id, values: toItemValues(item) })),
    apply: (rows) => ({ measurementItems: rows.map(toItem) }),
    lockedFields: ["category", "inputType", "options"],
    validate: (values, others) => ({
      name: others.some((o) => o.category === values.category && o.name === values.name && o.isRetired !== YES)
        ? "同じ名前の項目があります。"
        : undefined,
      options:
        values.inputType === "単一選択" && parseOptions(values.options).some((o) => Number.isNaN(o.score))
          ? "「名前=点数」を「、」でつないでください。"
          : undefined,
      high: values.low && Number(values.high) <= Number(values.low) ? "下限より大きくしてください。" : undefined,
    }),
  },
  {
    key: "看護問題",
    hasNoPeriod: true,
    note: "患者に使った問題は、変えることも消すこともできません",
    fields: () => [
      { name: "large", label: "大項目", required: true, width: "third" },
      { name: "middle", label: "中項目", required: true, width: "third" },
      { name: "small", label: "小項目", required: true, width: "third" },
      { name: "template", label: "計画のひな型の文章", type: "textarea", required: true },
    ],
    nameHeader: "小項目",
    nameOf: (v) => v.small,
    columns: [
      text("大項目", "large", "w-24"),
      text("中項目", "middle", "w-28"),
      { header: "ひな型", width: "w-1/3", cell: (v) => <span className="block truncate">{v.template}</span> },
    ],
    load: (data) =>
      data.nursingProblems.map((p, index) => {
        const [large, middle, small] = p.name.split("／");
        return { id: String(index + 1), values: { large, middle, small, template: p.template } };
      }),
    apply: (rows) => ({
      nursingProblems: rows.map(({ values: v }) => ({ name: problemName(v), template: v.template })),
    }),
    // BR-072
    protect: ({ values }, data) =>
      data.nursingPlans.some((p) => p.problem === problemName(values)) ? "患者に使われています" : undefined,
  },
  {
    key: "ファイルのフォルダ",
    hasNoPeriod: true,
    note: "すべての患者で同じフォルダを使います",
    fields: () => [{ name: "name", label: "名称", required: true }],
    nameOf: (v) => v.name,
    columns: [],
    load: (data) => data.fileFolders.map((name, index) => ({ id: String(index + 1), values: { name } })),
    apply: (rows) => ({ fileFolders: rows.map((r) => r.values.name) }),
    validate: uniqueNameOnly,
    protect: ({ values }, data) =>
      data.patientFiles.some((f) => f.folder === values.name) ? "このフォルダにファイルがあります" : undefined,
  },
];

const problemName = (v: FormValues) => [v.large, v.middle, v.small].join("／");

function uniqueNameOnly(values: FormValues, others: FormValues[]) {
  return { name: others.some((o) => o.name === values.name) ? "同じ名前のものがあります。" : undefined };
}

function numberFields(): FormField[] {
  const isNumber = (v: FormValues) => v.inputType === "数字";
  return [
    { name: "unit", label: "単位", width: "half", when: isNumber },
    { name: "digits", label: "小数点以下の桁数", type: "number", width: "third", when: isNumber },
    { name: "low", label: "正常範囲の下限（成人）", type: "number", width: "third", when: isNumber },
    { name: "high", label: "正常範囲の上限（成人）", type: "number", width: "third", when: isNumber },
  ];
}

const parseOptions = (value = "") =>
  value
    .split("、")
    .filter(Boolean)
    .map((part) => {
      const [label, score] = part.split("=");
      return { label, score: score ? Number(score) : Number.NaN };
    });

function toItemValues(item: MeasurementItem): FormValues {
  return {
    category: item.category,
    name: item.name,
    inputType: item.inputType,
    unit: item.unit ?? "",
    digits: item.digits === undefined ? "" : String(item.digits),
    low: item.normalRange ? formatNumber(item.normalRange[0]) : "",
    high: item.normalRange ? formatNumber(item.normalRange[1]) : "",
    options: item.options?.map((o) => `${o.label}=${o.score}`).join("、") ?? "",
    isRetired: flag(item.isRetired),
  };
}

function toItem({ id, values: v }: MasterRow): MeasurementItem {
  return {
    id,
    category: v.category,
    name: v.name,
    inputType: v.inputType as MeasurementItem["inputType"],
    unit: v.unit || undefined,
    digits: v.digits ? Number(v.digits) : undefined,
    normalRange: v.low && v.high ? [Number(v.low), Number(v.high)] : undefined,
    options: v.inputType === "単一選択" ? parseOptions(v.options) : undefined,
    isRetired: v.isRetired === YES,
  };
}

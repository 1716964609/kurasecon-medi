import type { FormField, FormValues } from "@/components/form-dialog";
import type { FakeData } from "@/fake/data";
import { formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";

// D04 と D05。どれも同じ部品で入力し、違いはこの表だけで表す。

export const PROFILE_KINDS = ["医療保険", "労災", "公費", "限度額", "減免", "介護保険", "過去の入院"] as const;
export type ProfileKind = (typeof PROFILE_KINDS)[number];

type ProfileForm = {
  description?: string;
  fields: (data: FakeData) => FormField[];
  /** 表に出す短い内容 */
  summary: (values: FormValues) => string;
  /** 期間の重なりを許さない（UC-019 の A3、UC-021 の A2） */
  isExclusive?: boolean;
  /** 保存はできるが、知らせること */
  warnings?: (values: FormValues) => string[];
};

const PERIOD: FormField[] = [
  { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
  { name: "endDate", label: "終了日", type: "date", width: "half" },
];

/** 末尾の桁が検証番号と合うか（BR-039）。右から 2 と 1 を交互に掛け、各位の数を足す */
export function hasValidCheckDigit(number: string) {
  const digits = [...number].map(Number);
  const check = digits.pop();
  const sum = digits
    .reverse()
    .map((digit, index) => digit * (index % 2 === 0 ? 2 : 1))
    .reduce((total, value) => total + Math.floor(value / 10) + (value % 10), 0);
  return (10 - (sum % 10)) % 10 === check;
}

function numberWarnings(label: string, value: string | undefined, lengths: number[]) {
  if (!value) return [];
  if (!/^\d+$/.test(value) || !lengths.includes(value.length))
    return [`${label}は ${lengths.join(" 桁か ")} 桁の数字です。`];
  return hasValidCheckDigit(value) ? [] : [`${label}の検証番号が合いません。`];
}

export const PROFILE_FORMS: Record<ProfileKind, ProfileForm> = {
  医療保険: {
    fields: () => [
      {
        name: "insuranceSystem",
        label: "保険制度",
        type: "select",
        options: [
          "協会",
          "組合",
          "共済",
          "国保",
          "後期高齢者",
          "国保（特別療養費）",
          "後期高齢者（特別療養費）",
          "公害",
          "自費",
        ],
        required: true,
        width: "half",
      },
      {
        name: "burdenRate",
        label: "負担割合",
        type: "select",
        options: ["0", "1", "2", "3", "10"],
        required: true,
        width: "half",
      },
      { name: "insurerNumber", label: "保険者番号", width: "half" },
      { name: "symbol", label: "記号", width: "half" },
      { name: "number", label: "番号", width: "half" },
      {
        name: "relationship",
        label: "本人か家族か",
        type: "select",
        options: ["本人", "家族"],
        required: true,
        width: "half",
      },
      ...PERIOD,
    ],
    summary: (v) =>
      v.insuranceSystem === "自費" ? "自費" : `${v.insuranceSystem} ${v.burdenRate}割 ${v.relationship}`,
    isExclusive: true,
    warnings: (v) => [
      ...numberWarnings("保険者番号", v.insurerNumber, [6, 8]),
      ...(v.insuranceSystem?.endsWith("（特別療養費）") ? ["10 割で計算し、レセプトには含めません。"] : []),
    ],
  },
  労災: {
    fields: () => [
      {
        name: "type",
        label: "種類",
        type: "select",
        options: ["短期給付", "その他（UKE を出力しない）"],
        required: true,
        width: "half",
      },
      {
        name: "category",
        label: "区分",
        type: "select",
        options: ["業務災害", "通勤災害"],
        required: true,
        width: "half",
      },
      { name: "laborInsuranceNumber", label: "労働保険番号", width: "half" },
      { name: "injuredOn", label: "負傷または発病の日", type: "date", required: true, width: "half" },
      { name: "businessName", label: "事業の名称", width: "half" },
      { name: "office", label: "労働基準監督署", width: "half" },
      ...PERIOD,
    ],
    summary: (v) => `${v.category}　${formatShortDate(v.injuredOn)} に負傷`,
    warnings: (v) => (v.laborInsuranceNumber ? [] : ["労働保険番号は、決まってから補えます。"]),
  },
  公費: {
    fields: () => [
      {
        name: "subsidy",
        label: "制度",
        type: "select",
        options: ["12 生活保護", "21 精神通院医療", "54 指定難病", "80 見本市の医療費助成"],
        required: true,
      },
      { name: "payerNumber", label: "負担者番号", width: "half" },
      { name: "recipientNumber", label: "受給者番号", width: "half" },
      { name: "incomeCategory", label: "所得区分", width: "half" },
      { name: "limit", label: "自己負担の上限額", type: "number", unit: "円", width: "half" },
      {
        name: "publicAssistance",
        label: "生活保護の本人支払額",
        type: "select",
        options: ["なし", "あり（外来と入院を合算）", "あり（別々に計算）"],
        required: true,
        when: (v) => !!v.subsidy?.startsWith("12"),
      },
      { name: "otherPaidOn", label: "他の医療機関で支払った日", type: "date", width: "half" },
      {
        name: "otherPaidAmount",
        label: "支払済みの額",
        type: "number",
        unit: "円",
        width: "half",
        when: (v) => !!v.otherPaidOn,
      },
      ...PERIOD,
    ],
    summary: (v) => [v.subsidy, v.limit && `上限 ${formatYen(Number(v.limit))}`].filter(Boolean).join("　"),
    warnings: (v) => [
      ...numberWarnings("負担者番号", v.payerNumber, [8]),
      ...numberWarnings("受給者番号", v.recipientNumber, [7]),
    ],
  },
  限度額: {
    fields: () => [
      {
        name: "category",
        label: "所得区分",
        type: "select",
        options: [
          "区分ア",
          "区分イ",
          "区分ウ",
          "区分エ",
          "区分オ",
          "現役並みⅠ",
          "現役並みⅡ",
          "現役並みⅢ",
          "一般Ⅰ",
          "一般Ⅱ",
          "住民税非課税Ⅰ",
          "住民税非課税Ⅱ",
        ],
        required: true,
      },
      { name: "isFrequent", label: "多数回該当", type: "check", width: "half" },
      { name: "isLongTerm", label: "長期入院該当", type: "check", width: "half" },
      ...PERIOD,
    ],
    summary: (v) =>
      [v.category, v.isFrequent && "多数回該当", v.isLongTerm && "長期入院該当"].filter(Boolean).join("　"),
    isExclusive: true,
    description: "多数回該当は、該当した月から別の 1 件として登録します。",
  },
  減免: {
    fields: () => [
      { name: "type", label: "区分", type: "select", options: ["減額", "免除", "支払猶予"], required: true },
      ...PERIOD,
    ],
    summary: (v) => v.type,
    isExclusive: true,
    warnings: (v) =>
      v.type === "減額"
        ? ["減額は自動では計算しません。会計で負担額を直してください。"]
        : v.type
          ? ["負担額を 0 円として計算します。"]
          : [],
  },
  介護保険: {
    description: "登録だけを行い、請求には使いません。",
    fields: () => [
      {
        name: "careLevel",
        label: "要介護度",
        type: "select",
        options: ["要支援1", "要支援2", "要介護1", "要介護2", "要介護3", "要介護4", "要介護5"],
        width: "half",
      },
      {
        name: "isCertified",
        label: "認定の有無",
        type: "select",
        options: ["有", "無", "不明"],
        required: true,
        width: "half",
      },
      ...PERIOD,
    ],
    summary: (v) => [`認定 ${v.isCertified}`, v.careLevel].filter(Boolean).join("　"),
  },
  過去の入院: {
    description: "過去 3 か月に、ほかの医療機関に入院していたかを尋ねます。",
    fields: () => [
      { name: "institution", label: "医療機関名", required: true, width: "half" },
      { name: "institutionCode", label: "医療機関コード", width: "half" },
      { name: "startDate", label: "入院日", type: "date", required: true, width: "half" },
      { name: "endDate", label: "退院日", type: "date", required: true, width: "half" },
      { name: "disease", label: "傷病名", required: true, width: "half" },
      { name: "feeType", label: "入院料の種類", width: "half" },
      {
        name: "basis",
        label: "根拠",
        type: "select",
        options: ["退院証明書", "本人・家族", "電話で照会"],
        required: true,
        width: "half",
      },
      { name: "isRelapse", label: "治癒したあとに、再び発病した", type: "check", width: "half" },
      { name: "isAffiliated", label: "自院と特別の関係にある", type: "check", width: "half" },
      { name: "isSpecialDisease", label: "悪性腫瘍か指定難病", type: "check", width: "half" },
    ],
    summary: (v) => [v.institution, v.disease].filter(Boolean).join("　"),
  },
};

import type { Option } from "@/components/form";
import type { FormField, FormValues } from "@/components/form-dialog";
import {
  CONSENT_ITEMS,
  CONTACT_KINDS,
  COUNTERPARTS,
  FINDING_KINDS,
  INSURER_ROLES,
  POLICE_REPORTS,
  SIGNERS,
  SITUATIONS,
  WORK_RELATIONS,
} from "./types";

// 重ねる表示の入力欄。どれも同じ部品で作るので、違いはここだけに書く。

/** D26 交通事故の登録（UC-080） */
export const ACCIDENT_FIELDS: FormField[] = [
  { name: "accidentDate", label: "事故日", type: "date", required: true, width: "third" },
  { name: "accidentTime", label: "時刻", type: "time", width: "third" },
  { name: "firstVisitOn", label: "自院の初診日", type: "date", required: true, width: "third" },
  {
    name: "workRelation",
    label: "仕事中か通勤中か",
    type: "select",
    options: WORK_RELATIONS,
    required: true,
    width: "half",
  },
  { name: "counterpart", label: "相手の状況", type: "select", options: COUNTERPARTS, required: true, width: "half" },
  { name: "situation", label: "患者の状況", type: "select", options: SITUATIONS, width: "half" },
  {
    name: "policeReport",
    label: "警察への届出",
    type: "select",
    options: POLICE_REPORTS,
    required: true,
    width: "half",
  },
  { name: "place", label: "場所", maxLength: 200, width: "half" },
  { name: "injuredSite", label: "けがをした部位", maxLength: 500, width: "half" },
  { name: "previousInstitution", label: "前に治療した医療機関", maxLength: 200, width: "half" },
  {
    name: "previousFirstVisitOn",
    label: "そこでの初診日",
    type: "date",
    width: "half",
    when: (v) => !!v.previousInstitution,
  },
  { name: "memo", label: "備考（文書には載せない）", maxLength: 500 },
];

export function validateAccident({ accidentDate, firstVisitOn }: FormValues, today: string) {
  return {
    accidentDate: accidentDate > today ? "未来の日付は選べません。" : undefined,
    firstVisitOn: firstVisitOn && firstVisitOn < accidentDate ? "事故日より前にはできません。" : undefined,
  };
}

export const NEW_INSURER = { value: "new", label: "一覧にない会社を登録する" };
/** 事故に関わる保険会社。来院した日に分からないものは、空のまま登録できる（BR-311） */
export const insurerFields = (insurers: Option[]): FormField[] => {
  const isNew = (v: FormValues) => v.insurerId === NEW_INSURER.value;
  return [
    {
      name: "insurerId",
      label: "保険会社",
      type: "select",
      options: [...insurers, NEW_INSURER],
      required: true,
      width: "half",
    },
    { name: "role", label: "役割", type: "select", options: INSURER_ROLES, required: true, width: "half" },
    { name: "name", label: "会社の名称", required: true, width: "half", when: isNew },
    { name: "department", label: "送付先の部署", width: "half", when: isNew },
    { name: "address", label: "住所", width: "half", when: isNew },
    { name: "phone", label: "電話番号", width: "half", when: isNew },
    { name: "claimNumber", label: "事故の受付番号", maxLength: 50, width: "half" },
    { name: "policyNumber", label: "証券番号か証明書番号", maxLength: 50, width: "half" },
    { name: "contactPerson", label: "担当者", maxLength: 100, width: "half" },
    { name: "contactPhone", label: "担当者の電話番号", maxLength: 20, width: "half" },
  ];
};

/** 同意書の入力。D29 と、支払方法を決めるとき（D27）で同じものを使う */
export const consentFields = (when?: FormField["when"]): FormField[] => [
  {
    name: "consentItems",
    label: "渡してよいもの",
    type: "multi",
    options: CONSENT_ITEMS,
    required: true,
    when,
  },
  { name: "consentedOn", label: "同意日", type: "date", required: true, width: "half", when },
  { name: "signer", label: "署名した人", type: "select", options: SIGNERS, required: true, width: "half", when },
];

/** D30 保険会社との連絡（UC-081、UC-085） */
export const contactFields = (insurers: Option[]): FormField[] => [
  {
    name: "direction",
    label: "向き",
    type: "select",
    options: [
      { value: "受けた", label: "相手から連絡を受けた" },
      { value: "かけた", label: "こちらから連絡した" },
    ],
    required: true,
    width: "half",
  },
  { name: "kind", label: "種類", type: "select", options: CONTACT_KINDS, required: true, width: "half" },
  { name: "accidentInsurerId", label: "保険会社", type: "select", options: insurers, width: "half" },
  { name: "contactedAt", label: "連絡した日時", type: "datetime-local", required: true, width: "half" },
  { name: "content", label: "内容", type: "textarea", required: true, maxLength: 2000 },
];

const isMotion = (v: FormValues) => v.kind === FINDING_KINDS[0];
/** 部位ごとの所見。可動域は、左右の両方を書く（BR-362） */
export const FINDING_COLUMNS: FormField[] = [
  { name: "kind", label: "種類", type: "select", options: FINDING_KINDS, required: true, width: "third" },
  { name: "site", label: "部位", required: true, width: "third" },
  { name: "movement", label: "運動（屈曲、外転など）", required: true, width: "third", when: isMotion },
  { name: "passiveRight", label: "他動　右（度）", type: "number", width: "third", when: isMotion },
  { name: "passiveLeft", label: "他動　左（度）", type: "number", width: "third", when: isMotion },
  { name: "activeRight", label: "自動　右（度）", type: "number", width: "third", when: isMotion },
  { name: "activeLeft", label: "自動　左（度）", type: "number", width: "third", when: isMotion },
  { name: "description", label: "所見、または他動で測れない理由", width: "third" },
];

/** 後遺障害診断書を確定する前の検査（UC-089 の手順 6） */
export function findingError(rows: FormValues[]) {
  for (const row of rows) {
    if (isMotion(row)) {
      const hasPassive = !!row.passiveRight && !!row.passiveLeft;
      const hasActive = !!row.activeRight && !!row.activeLeft;
      const name = [row.site, row.movement].filter(Boolean).join("の");
      if (!hasPassive && !hasActive) return `${name || "可動域"}は、左右の両方の角度を入れてください。`;
      if (!hasPassive && !row.description) return `${name}は、他動で測れない理由を書いてください。`;
    } else if (!row.description) {
      return `${row.site || row.kind || "所見"}の所見を書いてください。`;
    }
  }
  return undefined;
}

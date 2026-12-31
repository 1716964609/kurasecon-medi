import type { OtcJudgementInput, PrescriptionInput, PrescriptionRpInput, RpItemInput } from "@/gql/graphql";
import { omit } from "@/lib/utils";
import { formsOf, type Medicine } from "./item-search";
import { plain } from "./order-summary";
import type { OtcCheck } from "./otc-similar";
import type { RpView } from "./order-view";

/** 入力中の薬。画面に出す名前などを、送る形に足したもの */
export type DraftItem = RpItemInput & { name: string; unit: string; isNarcotic: boolean };
/** 入力中の Rp。number は並びの番号ではなく、画面の目印 */
export type DraftRp = Omit<PrescriptionRpInput, "items"> & { number: number; items: DraftItem[] };

/** 処方できる剤形。注射薬は、在宅自己注射の対象だけ */
export const prescribableForms = (medicine: Medicine) =>
  formsOf(medicine).filter((form) => form !== "注射" || medicine.medicine.isSelfInjectable);

export const newItem = ({ facilityMedicine: { id, name, unit }, medicine }: Medicine): DraftItem => ({
  facilityMedicineId: id,
  name,
  unit,
  isNarcotic: medicine.isNarcotic,
  dose: "",
});

/** 保存した処方を、入力の形に戻す。複製するときは、特別の料金を今の時点で選び直す */
export const toDraft = (rps: RpView[], { keepsJudgements }: { keepsJudgements: boolean }): DraftRp[] =>
  rps.map(({ rp, timings, items }) => ({
    number: rp.rpNumber,
    dosageForm: rp.dosageForm,
    dosageUsageId: rp.dosageUsageId,
    usageNote: rp.usageNote,
    isAsNeeded: rp.isAsNeeded,
    days: rp.days,
    repeatCount: rp.repeatCount,
    intervalDays: rp.intervalDays,
    isExcludedFromPolypharmacy: rp.isExcludedFromPolypharmacy,
    dispensingInstruction: rp.dispensingInstruction,
    bodySite: rp.bodySite,
    excessReason: rp.excessReason,
    timings,
    items: items.map(({ code, name, isNarcotic, item, otcSimilarJudgement }) => ({
      name,
      isNarcotic,
      facilityMedicineId: item.facilityMedicineId,
      equipmentCode: item.equipmentMasterId ? code : null,
      dose: plain(item.dose),
      unit: item.unit,
      billingQuantity: item.billingQuantity,
      isBroughtIn: item.isBroughtIn,
      isWardStock: item.isWardStock,
      genericSubstitution: item.genericSubstitution,
      noSubstitutionReason: item.noSubstitutionReason,
      selectedTreatmentReason: item.selectedTreatmentReason,
      comment: item.comment,
      isCommentPrinted: item.isCommentPrinted,
      otcJudgement: keepsJudgements ? otcSimilarJudgement : null,
    })),
  }));

/** 医師が選んだ判断。まだなら、過去の使用から決まる最初の判断（UC-035 の A2） */
export function judgementOf(item: DraftItem, check: OtcCheck | undefined): OtcJudgementInput | null {
  const medicine = check?.medicines.find((m) => m.facilityMedicineId === item.facilityMedicineId);
  if (!medicine || check?.automaticReason) return null;
  return item.otcJudgement ?? (medicine.suggestedResult && { result: medicine.suggestedResult });
}

/** 送る形にする。職員が代わりに入力するときは、特別の料金を送らない（BR-091） */
export function toRps(rps: DraftRp[], check: OtcCheck | undefined, isDoctor: boolean): PrescriptionInput["rps"] {
  return rps.map((rp) => ({
    ...omit(rp, "number"),
    items: rp.items.map((item) => ({
      ...omit(item, "name", "isNarcotic"),
      dose: item.dose || "0",
      otcJudgement: isDoctor ? judgementOf(item, check) : null,
    })),
  }));
}

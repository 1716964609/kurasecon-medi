import type { FakeData } from "@/fake/data";
import type { Claim, Patient, ProfileEntry } from "@/fake/types";
import { accidentCombinations } from "@/fake/screens/accidents/combination";

export const SELF_PAY = "自費";
const NOT_ON_RECEIPT = "載せない";
export const ALL_RECEIPTS = "すべての医療保険";

/** INSURANCE_COMBINATION。1 回の会計で使う、保険と公費の組合せ */
export type Combination = { name: string; subsidy?: ProfileEntry };

/** その日に選べる組合せ。先頭が、ふだん使うもの */
export function combinationsOf(data: FakeData, patient: Patient, on: string): Combination[] {
  const { insuranceSystem, burdenRate } = patient.insurance;
  const entries = data.profileEntries.filter(
    ({ patientId, values: v }) =>
      patientId === patient.id && (v.startDate ?? "") <= on && (!v.endDate || v.endDate >= on),
  );
  const main = `${insuranceSystem} ${burdenRate}割`;
  return [
    ...(insuranceSystem === SELF_PAY
      ? []
      : [
          ...entries
            .filter((e) => e.kind === "公費")
            .map((subsidy) => ({ name: `${main} + ${subsidy.values.subsidy.replace(/^\d+ /, "")}`, subsidy })),
          { name: main },
        ]),
    ...entries.filter((e) => e.kind === "労災").map((e) => ({ name: `労災 ${e.values.category}` })),
    ...accidentCombinations(data, patient, on).map((name) => ({ name })),
    { name: SELF_PAY },
  ];
}

/** 傷病名、症状詳記、摘要欄を載せるレセプトの選択肢（BR-064、BR-201）。公費が違っても、同じレセプトになる */
export function receiptOptions(data: FakeData, patient: Patient, on: string) {
  // 自賠責のレセプトは作らない。第三者行為は、同じ医療保険のレセプトに入る（BR-352、BR-365）
  const names = combinationsOf(data, patient, on)
    .map(({ name }) => name.split(" + ")[0])
    .filter((name) => !name.startsWith("自賠責") && !name.includes("第三者行為"));
  return [ALL_RECEIPTS, ...new Set(names.filter((name) => name !== SELF_PAY)), NOT_ON_RECEIPT];
}

/** 労災を選んでいない傷病名は、労災のレセプトに載らない */
export function appearsOn(receipt: string | undefined, claim: Claim, isDisease: boolean) {
  if (receipt === undefined) return !isDisease || claim.payer !== "労災";
  return receipt === claim.insurance;
}

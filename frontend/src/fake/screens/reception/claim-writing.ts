import type { Declaration, Patient } from "@/fake/types";

/** 資格が分からないままの請求の書き方（BR-255）。順番と桁数は docs/score-references.md の第 8 節 */
export function claimWriting(declaration: Declaration, patient: Patient) {
  if (declaration.known !== "分からない") {
    const { insurerNumber, number } = patient.insurance;
    return {
      insurerNumber,
      number,
      remarks: declaration.known === "過去の資格" ? ["旧資格情報"] : [],
      missing: [],
    };
  }
  const { kind, insurer, employer, address, phone, contactedOn } = declaration;
  const items = {
    患者のカナ氏名: patient.kana,
    保険の種類: kind,
    保険者の名称: insurer,
    事業所名: employer,
    住所: address,
    連絡先: phone,
    患者に連絡した日: contactedOn,
  };
  return {
    insurerNumber: "7".repeat(8),
    number: "7".repeat(kind === "後期" ? 8 : 9),
    remarks: ["不詳", ...Object.values(items).filter((value) => !!value)],
    missing: Object.entries(items)
      .filter(([, value]) => !value)
      .map(([label]) => label),
  };
}

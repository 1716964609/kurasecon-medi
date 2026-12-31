import {
  OTC_EXEMPT_REASONS,
  type Medicine,
  type OtcJudgement,
  type Patient,
  type PregnancyAnswer,
  type Prescription,
  type Rp,
} from "@/fake/types";

/** 一部保険外療養が始まる日（BR-092） */
const OTC_CHARGE_STARTS_ON = "2027-03-01";
/** 貼付剤は、これを超えると理由が要る（BR-086） */
const MAX_PATCHES = 63;

/** 18 歳に達した日以後の最初の 3 月 31 日まで（BR-087）。達した日は誕生日の前日なので、4 月 1 日生まれは同じ年度に入る。 */
function isUntilFiscalYearOf18(birthDate: string, on: string) {
  const turns18In = Number(birthDate.slice(0, 4)) + 18;
  const lastYear = birthDate.slice(5) <= "04-01" ? turns18In : turns18In + 1;
  return on <= `${lastYear}-03-31`;
}

export function needsOtcJudgement(medicine: Medicine, on: string) {
  return medicine.isOtcSimilar && on >= OTC_CHARGE_STARTS_ON;
}

/** 処方を出す場面。セットを作るときは、患者がまだ決まっていない */
export type Situation = {
  on: string;
  patient?: Patient;
  isInpatient?: boolean;
  /** 入力している人が、麻薬施用者免許番号を持つ医師かどうか（BR-080） */
  canPrescribeNarcotic?: boolean;
  /** 病棟の定期処方。締切がまだ来ていない日だけ（BR-082） */
  regular?: { cycle: number; dates: string[] };
  usesRefill?: boolean;
  /** 今日の、妊娠と授乳の回答 */
  pregnancyAnswer?: PregnancyAnswer;
};

/** 登録内容だけで決まるときは、自動で「―」にする（UC-035 の A1） */
export function initialOtcJudgement(
  medicine: Medicine,
  { on, patient, isInpatient }: Situation,
): OtcJudgement | undefined {
  if (!patient || !needsOtcJudgement(medicine, on)) return undefined;
  if (isInpatient) return { result: "―", exemptReason: "入院時" };
  return isUntilFiscalYearOf18(patient.birthDate, on) ? { result: "―", exemptReason: "18歳年度末まで" } : undefined;
}

/** 妊娠か授乳を確かめておく薬か。対象になる薬は、妊婦と授乳婦で違う（BR-256） */
export function needsPregnancyAnswer(medicines: Medicine[], patient: Patient | undefined, on: string) {
  return (
    patient?.sex === "女" &&
    medicines.some((m) => needsOtcJudgement(m, on) && (m.excludesPregnant || m.excludesNursing))
  );
}

/** 選べる理由。「妊婦・授乳婦」は、当てはまる今日の回答があるときだけにする */
export function exemptReasons(medicine: Medicine, answer: PregnancyAnswer | undefined) {
  const isExempt =
    (medicine.excludesPregnant && !!answer && answer.pregnancy !== "していない") ||
    (medicine.excludesNursing && answer?.isLactating);
  return OTC_EXEMPT_REASONS.filter((reason) => reason !== "妊婦・授乳婦" || isExempt);
}

export function isJudged(judgement: OtcJudgement | undefined) {
  return judgement?.result === "○" || judgement?.exemptReason !== undefined;
}

/** まだ特別の料金を選んでいない薬の名前 */
export function unjudgedMedicines(prescription: Prescription, on: string) {
  return prescription.rps
    .flatMap((rp) => rp.items)
    .filter((item) => needsOtcJudgement(item.medicine, on) && !isJudged(item.otcJudgement))
    .map((item) => item.medicine.name);
}

/** 前回の処方を今日の分に写す（UC-027 の A2）。特別の料金は、今日の時点で判断し直す。 */
export function copyPrescription(
  { kind, dispensing, category, refillCount, rps }: Prescription,
  situation: Situation,
): Prescription {
  return {
    kind,
    dispensing,
    category: situation.isInpatient ? (category ?? "臨時") : undefined,
    refillCount: situation.isInpatient ? undefined : refillCount,
    rps: rps.map((rp) => ({
      ...rp,
      stoppedFrom: undefined,
      items: rp.items.map((item) => ({
        ...item,
        otcJudgement: initialOtcJudgement(item.medicine, situation),
      })),
    })),
  };
}

/** Rp ごとの入力の誤り（UC-034 の A5、BR-077、BR-078、BR-086） */
export function validateRp(rp: Rp, { on, patient, canPrescribeNarcotic, pregnancyAnswer }: Situation): string[] {
  const errors: string[] = [];
  const isInternal = rp.items[0].medicine.dosageForm === "内用";
  if (rp.items.some((item) => !(item.dose > 0))) errors.push("用量を入れてください。");
  if (!rp.usage && !rp.usageNote) errors.push("用法を選ぶか、補足に投与方法を書いてください。");
  if (isInternal && rp.usage?.isAsNeeded && !rp.repeatCount) errors.push("回数を入れてください。");
  if (isInternal && !rp.usage?.isAsNeeded && !rp.days) errors.push("日数を入れてください。");
  if (rp.items.some((item) => item.medicine.unit === "枚" && item.dose > MAX_PATCHES) && !rp.usageNote)
    errors.push(`${MAX_PATCHES} 枚を超えるときは、補足に理由を書いてください。`);
  for (const item of rp.items) {
    if (patient && item.medicine.isNarcotic && !canPrescribeNarcotic)
      errors.push(
        `${item.medicine.name}：麻薬は、麻薬施用者免許番号を登録した医師だけが処方できます。代行入力もできません。`,
      );
    if (item.genericSubstitution === "変更不可" && !item.substitutionReason)
      errors.push(`${item.medicine.name}：後発品に変えられない理由を選んでください。`);
    if (item.printsComment && !item.comment)
      errors.push(`${item.medicine.name}：処方箋の備考欄に印字するコメントを書いてください。`);
    if (
      item.otcJudgement?.result === "―" &&
      item.otcJudgement.exemptReason === "妊婦・授乳婦" &&
      !exemptReasons(item.medicine, pregnancyAnswer).includes("妊婦・授乳婦")
    )
      errors.push(`${item.medicine.name}：支払わない理由が、妊娠と授乳の回答と合っていません。`);
    if (patient && needsOtcJudgement(item.medicine, on) && !isJudged(item.otcJudgement))
      errors.push(
        item.otcJudgement
          ? `${item.medicine.name}：支払わない理由を選んでください。`
          : `${item.medicine.name}：特別の料金を選んでください。`,
      );
  }
  return errors;
}

/** 用量が何の量かを示す。内用は 1 日量、頓用は 1 回量、外用は全部の量とする */
export function doseLabel(rp: Rp) {
  if (rp.items[0].medicine.dosageForm === "外用") return "全量";
  return rp.usage?.isAsNeeded ? "1回" : "1日";
}

export function amountOf(rp: Rp) {
  if (rp.usage?.isAsNeeded && rp.repeatCount) return `${rp.repeatCount}回分`;
  return rp.days ? `${rp.days}日分` : "";
}

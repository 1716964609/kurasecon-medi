import { graphql } from "@/gql";
import type { OtcJudgementInput, OtcSimilarCheckQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

// 一部保険外療養（OTC 類似薬）の「特別の料金」（UC-035）。対象かどうかと、選べる理由は、バックエンドが決める

const CHECK = graphql(`
  query OtcSimilarCheck($patientId: Long!, $medicineIds: [Long!]!, $isInpatient: Boolean!, $on: Date!) {
    otcSimilarCheck(patientId: $patientId, facilityMedicineIds: $medicineIds, isInpatient: $isInpatient, on: $on) {
      automaticReason
      pregnancyNotice
      pregnancyAnswer {
        answeredOn
        pregnancy
        isLactating
        method
      }
      medicines {
        facilityMedicineId
        suggestedResult
        usedSince
        longTermFrom
        master {
          isExemptForPregnancy
          isExemptForLactation
          longTermCondition
        }
        exemptIndications {
          indication
        }
        previous {
          prescribedOn
          judgement {
            result
            exemptReason
          }
        }
      }
    }
  }
`);

export type OtcCheck = OtcSimilarCheckQuery["otcSimilarCheck"];
export type OtcMedicine = OtcCheck["medicines"][number];

/** 処方する薬のうち、特別の料金の対象になるものと、判断に使う情報 */
export function useOtcCheck({
  patientId,
  medicineIds,
  isInpatient,
  on,
}: {
  /** セットを作るときは、患者がいないので確かめない */
  patientId: number | undefined;
  medicineIds: (number | null | undefined)[];
  isInpatient: boolean;
  on: string;
}): OtcCheck | undefined {
  const ids = [...new Set(medicineIds)].filter((id) => typeof id === "number").sort((a, b) => a - b);
  const enabled = ids.length > 0 && patientId !== undefined;
  const { data } = useData(CHECK, { patientId: patientId ?? 0, medicineIds: ids, isInpatient, on }, { enabled });
  return enabled ? data?.otcSimilarCheck : undefined;
}

/** 妊娠か授乳を確かめておく薬があるか（BR-256） */
export const needsPregnancyAnswer = (check: OtcCheck | undefined) =>
  !!check &&
  !check.automaticReason &&
  // 女性でなければ、知らせも回答もない
  (check.pregnancyNotice !== null || check.pregnancyAnswer !== null) &&
  check.medicines.some(({ master }) => master.isExemptForPregnancy || master.isExemptForLactation);

type Reason = NonNullable<OtcJudgementInput["exemptReason"]>;

/** 選べる理由。18 歳年度末までと入院時は、自動で決まるので出さない */
export function exemptReasons({ master, exemptIndications }: OtcMedicine, answer: OtcCheck["pregnancyAnswer"]) {
  const isExempt =
    (master.isExemptForPregnancy && !!answer && answer.pregnancy !== "していない") ||
    (master.isExemptForLactation && !!answer?.isLactating);
  const reasons: (Reason | false)[] = [
    "がん",
    "指定難病・小児慢性",
    "国の公費",
    "検査・処置・手術",
    "長期使用",
    exemptIndications.length > 0 && "OTCにない効能",
    isExempt && "妊婦・授乳婦",
  ];
  return reasons.filter((reason) => reason !== false);
}

export const isJudged = (judgement: OtcJudgementInput | null | undefined) =>
  judgement?.result === "○" || !!judgement?.exemptReason;

export const describeJudgement = ({ result, exemptReason }: Pick<OtcJudgementInput, "result" | "exemptReason">) =>
  result === "○" ? "○ 支払う" : `― 支払わない（${exemptReason}）`;

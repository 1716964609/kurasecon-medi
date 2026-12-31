import type { FakeData } from "@/fake/data";
import type { Claim } from "@/fake/types";
import { appearsOn } from "@/fake/screens/patient/combinations";

/** UKE_GENERATION_ERROR の種類のうち、見本で扱うもの */
export type ClaimProblem = {
  type:
    | "外来請求未確定"
    | "未取込オーダー"
    | "必須コメントなし"
    | "傷病名なし"
    | "疑い病名"
    | "当月の情報なし"
    | "監督署未登録";
  message: string;
  /** 請求ファイルに入れられないもの */
  isBlocking: boolean;
};

export const isHeld = (claim: Claim) => claim.status === "請求保留" || claim.status === "システム保留";

const isInMonth = (period: { startDate: string; endDate?: string }, month: string) =>
  period.startDate.slice(0, 7) <= month && (!period.endDate || period.endDate.slice(0, 7) >= month);

export function diseasesOf(data: FakeData, claim: Claim) {
  return data.diseases.filter(
    (d) =>
      d.patientId === claim.patientId &&
      d.scope.includes(claim.scope) &&
      isInMonth(d, claim.month) &&
      appearsOn(d.receipt, claim, true),
  );
}

export function notesOf(data: FakeData, claim: Claim) {
  return data.claimNotes.filter(
    (n) =>
      n.patientId === claim.patientId &&
      n.scope === claim.scope &&
      appearsOn(n.receipt, claim, false) &&
      n.startMonth <= claim.month &&
      (!n.endMonth || n.endMonth >= claim.month),
  );
}

/** レセプトの点検（UC-068 の手順 6、UC-069 の手順 2） */
export function checkClaim(data: FakeData, claim: Claim): ClaimProblem[] {
  const problems: ClaimProblem[] = [];
  const diseases = diseasesOf(data, claim);
  if (diseases.length === 0)
    problems.push({ type: "傷病名なし", message: "この月に続いている傷病名がありません。", isBlocking: true });
  if (diseases.length > 0 && diseases.every((d) => d.isSuspected))
    problems.push({ type: "疑い病名", message: "傷病名が、疑いのままです。", isBlocking: false });

  if (claim.scope === "外来") {
    const isOpen = data.accountings.some((a) => {
      const session = data.sessions.find((s) => s.id === a.sessionId);
      return (
        session?.patientId === claim.patientId && session.scheduledAt.startsWith(claim.month) && a.status !== "確定"
      );
    });
    if (isOpen)
      problems.push({ type: "外来請求未確定", message: "確定していない外来会計があります。", isBlocking: true });
  } else {
    // 入院は、確定していなくても出せる（BR-203）
    const calendar = data.costCalendars.find(
      (c) =>
        c.month === claim.month &&
        data.hospitalizations.find((h) => h.id === c.hospitalizationId)?.patientId === claim.patientId,
    );
    if (calendar?.conflicts.some((c) => !c.resolution))
      problems.push({ type: "未取込オーダー", message: "まだ取り込んでいないオーダーがあります。", isBlocking: true });
  }
  if (claim.payer === "労災") {
    if (!claim.accident)
      problems.push({ type: "当月の情報なし", message: "労災の当月の情報が登録されていません。", isBlocking: true });
    if (!claim.office)
      problems.push({ type: "監督署未登録", message: "労働基準監督署が登録されていません。", isBlocking: true });
  }
  return problems;
}

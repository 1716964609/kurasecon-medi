import type { SessionRowFragment } from "@/gql/graphql";

type Qualification = SessionRowFragment["qualification"];

/** 今日、保険の資格を確かめたか（BR-272）。前の日までの確認は数えない */
export function qualificationState(
  { lastCheck, insuranceConfirmedAt, hasOpenDeclaration }: Qualification,
  today: string,
) {
  if (hasOpenDeclaration) return "申立書";
  const confirmedAt = insuranceConfirmedAt?.startsWith(today) ? insuranceConfirmedAt : "";
  // 登録との違いは、反映すると確かめたことになる
  if (lastCheck?.checkedAt.startsWith(today) && lastCheck.result !== "一致" && confirmedAt <= lastCheck.checkedAt) {
    return lastCheck.result;
  }
  return confirmedAt ? "確認済" : "未確認";
}

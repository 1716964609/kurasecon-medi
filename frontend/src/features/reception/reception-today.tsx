"use client";

import { TodayBar, type TodayItem } from "@/components/today-bar";
import { useWorkCounts } from "@/features/requests/work-counts";
import { menuLinks } from "@/lib/role-home";
import { useMe } from "@/lib/use-me";

/** レセプトの請求の締切の日 */
const CLAIM_DEADLINE = 10;

/** 「外来」から仕事を始める、医師と医事課に出す */
export function ReceptionToday({
  today,
  waitingToPay,
}: {
  today: string;
  /** 会計を待っている人数 */
  waitingToPay: number;
}) {
  const { role, counts } = useWorkCounts(today);
  const staffId = useMe()?.staff.id;
  const day = Number(today.slice(8));

  const ordersAt = (view: string) => {
    const url = new URL(menuLinks({ role, staffId }).orders, "http://menu");
    url.searchParams.set("view", view);
    return url.pathname + url.search;
  };
  const counted = (view: keyof typeof counts, label: string = view): TodayItem[] =>
    counts[view] ? [{ label, note: `${counts[view]}件`, href: ordersAt(view) }] : [];

  if (role === "医師")
    return <TodayBar items={[...counted("承認待ち"), ...counted("算定の確認"), ...counted("診断書の確定")]} />;
  if (role === "医療事務")
    return (
      <TodayBar
        items={[
          ...(waitingToPay > 0
            ? [
                {
                  label: "会計待",
                  note: `${waitingToPay}人`,
                  href: `/reception?${new URLSearchParams({ status: "会計待" })}`,
                },
              ]
            : []),
          ...counted("算定の確認", "医師からの返事"),
          ...(day <= CLAIM_DEADLINE
            ? [
                {
                  label: "レセプトの締切",
                  note: day === CLAIM_DEADLINE ? "今日まで" : `あと ${CLAIM_DEADLINE - day} 日`,
                  href: "/claims",
                },
              ]
            : []),
        ]}
      />
    );
  return null;
}

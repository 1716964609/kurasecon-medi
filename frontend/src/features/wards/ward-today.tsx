"use client";

import { TodayBar, type TodayItem } from "@/components/today-bar";
import { useWorkCounts } from "@/features/requests/work-counts";
import { graphql } from "@/gql";
import { useData } from "@/lib/query";
import { menuLinks } from "@/lib/role-home";
import { TARGET_WARDS } from "./nursing-need";
import type { WardStatus } from "./ward-status";

const WARD_WORK = graphql(`
  query WardWork($wardId: Long!, $date: Date!, $needsAssessment: Boolean!) {
    scheduledTasks(wardId: $wardId, from: $date) {
      status
      rp {
        usageName
      }
    }
    nursingNeeds(wardId: $wardId, date: $date) @include(if: $needsAssessment) {
      state
    }
  }
`);

/** 「病棟」から仕事を始める看護師に、選んでいる病棟の分を出す */
export function WardToday({
  ward,
  today,
  status,
}: {
  ward: { id: number; wardType: string };
  today: string;
  status: WardStatus | undefined;
}) {
  const { role, counts } = useWorkCounts(today);
  const isNurse = role === "看護師";
  const { data } = useData(
    WARD_WORK,
    { wardId: ward.id, date: today, needsAssessment: TARGET_WARDS.includes(ward.wardType) },
    { enabled: isNurse, pollSeconds: 60 },
  );
  if (!isNurse) return null;

  const item = (label: string, count: number | undefined, href: string): TodayItem[] =>
    count ? [{ label, note: `${count}件`, href }] : [];
  const movesAt = (view: string) => `/wards?${new URLSearchParams({ ward: String(ward.id), view })}`;
  const { orders } = menuLinks({ role, staffId: undefined });
  const isToday = ({ plannedOn }: { plannedOn: string | null }) => plannedOn === today;

  return (
    <TodayBar
      items={[
        ...item(
          "注射の実施",
          data?.scheduledTasks.filter(({ rp, status }) => rp && (status === "未投与" || status === "予定日超過"))
            .length,
          `/wards/${ward.id}/injections`,
        ),
        ...item(
          "看護必要度の評価",
          data?.nursingNeeds?.filter(({ state }) => state === "未評価").length,
          `/wards/${ward.id}/nursing-need`,
        ),
        ...item("今日の入室", status?.arrivals.filter(isToday).length, movesAt("入室予定")),
        ...item("今日の退室", status?.departures.filter(isToday).length, movesAt("退室予定")),
        ...item("輸血の受諾", counts.受諾待ち, orders),
        ...item("算定の確認", counts.算定の確認, `/requests?${new URLSearchParams({ view: "算定の確認" })}`),
      ]}
    />
  );
}

"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { graphql } from "@/gql";
import { formatMonth } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useData } from "@/lib/query";

graphql(`
  fragment StatisticFields on ReviewStatistic {
    code
    name
    count
    reducedPoints
  }
`);

const STATISTICS = graphql(`
  query ReviewStatistics($from: String!, $to: String!) {
    reviewStatistics(from: $from, to: $to) {
      totalCount
      totalReducedPoints
      byItem {
        ...StatisticFields
      }
      byReason {
        ...StatisticFields
      }
      byDoctor {
        ...StatisticFields
      }
    }
  }
`);

const GROUPS = { 項目: "byItem", 理由: "byReason", 医師: "byDoctor" } as const;
type Group = keyof typeof GROUPS;

/** 減点を項目、理由、医師ごとにまとめ、翌月の点検に使う（UC-073 の A1、BR-219）。多い順に届く */
export function ReviewSummary({ from, to }: { from: string; to: string }) {
  const [group, setGroup] = useState<Group>("項目");
  const query = useData(STATISTICS, { from, to });
  const statistics = query.data?.reviewStatistics;
  return (
    <>
      <ScreenTitle
        title="減点の集計"
        note={
          statistics &&
          `${formatMonth(from)}～${formatMonth(to)}の請求　${statistics.totalCount}件　${formatNumber(Number(statistics.totalReducedPoints))}点`
        }
      >
        <Chips
          label="まとめ方"
          options={Object.keys(GROUPS) as Group[]}
          value={group}
          onChange={(value) => setGroup(value)}
        />
      </ScreenTitle>
      <Loaded query={query}>
        {({ reviewStatistics }) => {
          const rows = reviewStatistics[GROUPS[group]].map((row, index) => ({ ...row, id: String(index) }));
          const largest = Math.max(1, ...rows.map(({ reducedPoints }) => Number(reducedPoints)));
          return (
            <DataTable
              rows={rows}
              title={({ name }) => name}
              titleHeader={group}
              detail={({ code }) => code}
              empty="この期間に、減点はありません。"
              columns={[
                { header: "件数", width: "w-20", align: "right", cell: ({ count }) => count },
                {
                  header: "減点",
                  width: "w-24",
                  align: "right",
                  cell: ({ reducedPoints }) => `${formatNumber(Number(reducedPoints))}点`,
                },
                {
                  header: "割合",
                  width: "w-1/3",
                  cell: ({ reducedPoints }) => (
                    <span
                      className="block h-3 rounded-r-sm bg-primary"
                      style={{ width: `${(Number(reducedPoints) / largest) * 100}%` }}
                    />
                  ),
                },
              ]}
            />
          );
        }}
      </Loaded>
    </>
  );
}

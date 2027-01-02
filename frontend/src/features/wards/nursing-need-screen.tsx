"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { NursingNeedsQuery } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";
import { AssessmentDialog, ExclusionDialog } from "./nursing-need-dialogs";
import { withWard } from "./with-ward";

const NURSING_NEEDS = graphql(`
  query NursingNeeds($wardId: Long!, $date: Date!, $monthStart: Date!) {
    nursingNeeds(wardId: $wardId, date: $date) {
      hospitalizationId
      dayNumber
      isAssessmentDay
      isAlwaysExcluded
      state
      excludedReason
      aPoints
      bPoints
      cPoints
      items
      bDetail
      bAssessedOn
      meetsStandard
      patient {
        patientNumber
        name
      }
    }
    nursingNeedSummary(wardId: $wardId, from: $monthStart, to: $date) {
      nursingNeedType
      matchingDays
      assessedDays
      ratio
      ambulanceCoefficient
      index
      unassessedDays
    }
  }
`);

export type NursingNeedRow = NursingNeedsQuery["nursingNeeds"][number];

/** 看護必要度を評価する病棟 */
const TARGET_WARDS = ["一般", "地域包括ケア"];

const STATE_VARIANT = { 未評価: "pending", 評価済: "done", 引き継ぎ: "outline", 対象外: "secondary" } as const;

/** S16 看護必要度（UC-054） */
export const NursingNeedScreen = withWard("need", function NursingNeed({ ward, now, layout }) {
  if (!TARGET_WARDS.includes(ward.wardType)) {
    return layout(
      <>
        <ScreenTitle title="看護必要度" />
        <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">
          {ward.name}は{ward.wardType}の病棟なので、評価の対象ではありません。
        </p>
      </>,
    );
  }
  return layout(<Assessments wardId={ward.id} today={now.slice(0, 10)} />);
});

function Assessments({ wardId, today }: { wardId: number; today: string }) {
  const [date, setDate] = useState(today);
  const [target, setTarget] = useState<{ type: "評価" | "対象外"; row: NursingNeedRow } | null>(null);
  const query = useData(NURSING_NEEDS, { wardId, date, monthStart: `${date.slice(0, 7)}-01` });
  const close = () => setTarget(null);

  return (
    <>
      <ScreenTitle title="看護必要度" note={query.data?.nursingNeedSummary.nursingNeedType ?? undefined}>
        <Input
          type="date"
          aria-label="評価する日"
          className="w-38"
          max={today}
          value={date}
          onChange={(event) => event.target.value && setDate(event.target.value)}
        />
      </ScreenTitle>
      <Loaded query={query}>
        {({ nursingNeeds: rows, nursingNeedSummary: summary }) => (
          <>
            <dl className="mb-5 grid grid-cols-3 gap-3">
              <Figure
                label="今月の、基準に該当する割合"
                value={`${Number(summary.ratio)}%`}
                note={`延べ ${summary.assessedDays}人のうち ${summary.matchingDays}人`}
              />
              <Figure
                label="今月の割合指数"
                value={summary.index === null ? "―" : `${Number(summary.index)}%`}
                note={
                  summary.ambulanceCoefficient === null
                    ? "救急搬送の件数が登録されていないか、指数を使わない病棟です"
                    : `救急患者応需係数 ${Number(summary.ambulanceCoefficient)}% を足した値`
                }
              />
              <Figure
                label={`${formatShortDate(date)} の未評価`}
                value={`${rows.filter(({ state }) => state === "未評価").length}人`}
                note={`今月の未評価は、延べ ${summary.unassessedDays}人`}
              />
            </dl>
            <DataTable
              rows={rows
                .map((row) => ({ ...row, id: String(row.hospitalizationId) }))
                .sort((a, b) => a.patient.patientNumber.localeCompare(b.patient.patientNumber))}
              title={(row) => row.patient.name}
              titleHeader="患者"
              number={(row) => row.patient.patientNumber}
              empty="この病棟に入院中の患者はいません。"
              columns={[
                { header: "入院", width: "w-20", cell: (row) => `${row.dayNumber}日目` },
                { header: "A", width: "w-14", align: "right", cell: (row) => pointsOf(row, row.aPoints) },
                { header: "B", width: "w-14", align: "right", cell: (row) => pointsOf(row, row.bPoints) },
                { header: "C", width: "w-14", align: "right", cell: (row) => pointsOf(row, row.cPoints) },
                { header: "A と C の項目", width: "w-36", wrap: true, cell: (row) => row.items.join("、") || "―" },
                {
                  header: "基準",
                  width: "w-20",
                  cell: (row) => (row.meetsStandard ? <Badge variant="info">該当</Badge> : "―"),
                },
                {
                  header: "評価",
                  width: "w-40",
                  wrap: true,
                  cell: (row) => (
                    <>
                      <Badge variant={STATE_VARIANT[row.state]}>{row.state}</Badge>
                      <span className="ml-1.5 text-xs text-muted-foreground">
                        {row.excludedReason ??
                          (row.state === "引き継ぎ" && row.bAssessedOn && `${formatShortDate(row.bAssessedOn)} の評価`)}
                      </span>
                    </>
                  ),
                },
                {
                  header: "操作",
                  width: "w-40",
                  cell: (row) =>
                    !row.isAlwaysExcluded && (
                      <span className="flex gap-1">
                        <Button
                          variant="secondary"
                          size="xs"
                          aria-label={`${row.patient.name}の B 項目を評価`}
                          onClick={() => setTarget({ type: "評価", row })}
                        >
                          B を評価
                        </Button>
                        {row.state !== "対象外" && (
                          <Button
                            variant="ghost"
                            size="xs"
                            aria-label={`${row.patient.name}を対象外にする`}
                            onClick={() => setTarget({ type: "対象外", row })}
                          >
                            対象外
                          </Button>
                        )}
                      </span>
                    ),
                },
              ]}
            />
          </>
        )}
      </Loaded>
      {target?.type === "評価" && <AssessmentDialog row={target.row} date={date} onClose={close} />}
      {target?.type === "対象外" && <ExclusionDialog row={target.row} date={date} onClose={close} />}
    </>
  );
}

const pointsOf = (row: NursingNeedRow, points: number) => (row.state === "対象外" ? "―" : points);

function Figure({ label, value, note }: { label: string; value: string; note: string }) {
  return (
    <div className="rounded-lg bg-muted px-5 py-4">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="text-2xl font-bold">{value}</dd>
      <dd className="text-xs text-muted-foreground">{note}</dd>
    </div>
  );
}

"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import { dayOfStay } from "@/fake/screens/dpc/dpc";
import { formatDate, formatShortDate } from "@/lib/format";
import { B_ITEMS, bTotal, exemptReasonOf, meetsCriterion, needsAssessmentOn } from "./nursing-need";
import { bedLabel, inpatientsOf } from "./stay";
import { withWard } from "./with-ward";

/** 救急搬送と病床数から求める係数（BR-139）。見本 */
const COEFFICIENT = 0.03;

/** S16 看護必要度（UC-054） */
export const NursingNeedScreen = withWard("need", function NursingNeed({ ward, layout }) {
  const { data, update } = useFakeStore();
  const [editingId, setEditingId] = useState<string | null>(null);
  const today = data.now.slice(0, 10);

  const rows = inpatientsOf(data, ward.id).map(({ stay, patient }) => {
    const history = data.assessments
      .filter((a) => a.hospitalizationId === stay.id && a.date <= today)
      .sort((a, b) => b.date.localeCompare(a.date));
    return {
      id: stay.id,
      patient,
      stay,
      day: dayOfStay(stay.admittedOn!, today),
      // 今日の評価がなければ、前回の B を引き継ぐ（UC-054 の A1）
      assessment: history.at(0),
      isDone: history[0]?.date === today,
      isDue: needsAssessmentOn(stay.admittedOn!, stay.dischargedOn, today),
      exemptReason: exemptReasonOf(patient.birthDate, today),
    };
  });
  const targets = rows.filter((row) => !row.exemptReason);
  const matched = targets.filter((row) => row.assessment && meetsCriterion(row.assessment)).length;
  const ratio = targets.length ? matched / targets.length : 0;
  const remaining = targets.filter((row) => row.isDue && !row.isDone).length;
  const editing = rows.find((row) => row.id === editingId);

  if (ward.type !== "一般") {
    return layout(
      <>
        <ScreenTitle title="看護必要度" />
        <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">
          {ward.name}は{ward.type}の病棟なので、評価の対象ではありません。
        </p>
      </>,
    );
  }

  const scoresOf = (values: FormValues) =>
    Object.fromEntries(B_ITEMS.map((item) => [item.name, scoreOf(item, values[item.name])]));

  return layout(
    <>
      <ScreenTitle title="看護必要度" note={`${formatDate(today)}　基準と点数は見本です`} />
      <dl className="mb-5 grid grid-cols-3 gap-3">
        <Figure
          label="基準に該当する割合"
          value={`${(ratio * 100).toFixed(1)}%`}
          note={`${targets.length}人のうち ${matched}人`}
        />
        <Figure
          label="指数"
          value={`${((ratio + COEFFICIENT) * 100).toFixed(1)}%`}
          note={`係数 ${COEFFICIENT * 100}% を足した値`}
        />
        <Figure
          label="今日まだ評価していない人"
          value={`${remaining}人`}
          note="入院 4 日目までは毎日、その後は 7 日ごと"
        />
      </dl>
      <DataTable
        rows={rows}
        title={(row) => row.patient.name}
        titleHeader="患者"
        detail={(row) => bedLabel(data, row.stay.roomId, row.stay.bed).replace(`${ward.name} `, "")}
        empty="この病棟に入院中の患者はいません。"
        columns={[
          { header: "入院", width: "w-20", cell: (row) => `${row.day}日目` },
          { header: "A", width: "w-14", align: "right", cell: (row) => row.assessment?.aScore ?? "―" },
          {
            header: "B",
            width: "w-14",
            align: "right",
            cell: (row) => (row.assessment ? bTotal(row.assessment.bScores) : "―"),
          },
          { header: "C", width: "w-14", align: "right", cell: (row) => row.assessment?.cScore ?? "―" },
          {
            header: "基準",
            width: "w-22",
            cell: (row) =>
              row.assessment && meetsCriterion(row.assessment) ? <Badge variant="info">該当</Badge> : "―",
          },
          {
            header: "今日の評価",
            width: "w-40",
            cell: (row) =>
              row.exemptReason ? (
                `対象外（${row.exemptReason}）`
              ) : row.isDone ? (
                <Badge variant="done">評価済み</Badge>
              ) : row.isDue ? (
                <Badge variant="pending">まだ</Badge>
              ) : (
                `${row.assessment ? formatShortDate(row.assessment.date) : "前回"} を引き継ぐ`
              ),
          },
          {
            header: "操作",
            width: "w-28",
            cell: (row) =>
              !row.exemptReason && (
                <Button
                  variant="secondary"
                  size="xs"
                  aria-label={`${row.patient.name}の B 項目を評価`}
                  onClick={() => setEditingId(row.id)}
                >
                  B を評価
                </Button>
              ),
          },
        ]}
      />
      {editing && (
        <FormDialog
          open
          wide
          onOpenChange={(open) => !open && setEditingId(null)}
          title="B 項目の評価"
          description={`${editing.patient.name}　入院 ${editing.day}日目。A と C は、オーダーと実施の記録から求めます。`}
          fields={B_ITEMS.map((item) => ({
            name: item.name,
            label: item.name,
            type: "select",
            options: item.options,
            required: true,
            width: "half",
          }))}
          initial={Object.fromEntries(
            B_ITEMS.map((item) => {
              const score = editing.assessment?.bScores[item.name];
              return [item.name, score === undefined ? "" : optionOf(item, score)];
            }),
          )}
          note={(values) => {
            const bScores = scoresOf(values);
            const { aScore = 0, cScore = 0 } = editing.assessment ?? {};
            return (
              <p className="rounded-lg bg-muted px-4 py-2.5">
                A {aScore}点　<strong>B {bTotal(bScores)}点</strong>　C {cScore}点　→　
                {meetsCriterion({ aScore, cScore, bScores }) ? <strong>基準に該当</strong> : "該当しない"}
              </p>
            );
          }}
          onSave={(values) => {
            update((d) => ({
              assessments: [
                ...d.assessments.filter((a) => !(a.hospitalizationId === editing.id && a.date === today)),
                {
                  id: nextId(d.assessments),
                  hospitalizationId: editing.id,
                  date: today,
                  aScore: editing.assessment?.aScore ?? 0,
                  cScore: editing.assessment?.cScore ?? 0,
                  bScores: scoresOf(values),
                  by: d.currentStaff,
                },
              ],
            }));
            setEditingId(null);
          }}
        />
      )}
    </>,
  );
});

type BItem = (typeof B_ITEMS)[number];
/** 「危険行動」だけは、ある場合を 2 点にする */
const pointOf = (item: BItem, index: number) => (item.name === "危険行動" ? index * 2 : index);
const scoreOf = (item: BItem, option: string) => pointOf(item, Math.max(0, item.options.indexOf(option)));
const optionOf = (item: BItem, score: number) => item.options.find((_, index) => pointOf(item, index) === score) ?? "";

function Figure({ label, value, note }: { label: string; value: string; note: string }) {
  return (
    <div className="rounded-lg bg-muted px-5 py-4">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="text-2xl font-bold">{value}</dd>
      <dd className="text-xs text-muted-foreground">{note}</dd>
    </div>
  );
}

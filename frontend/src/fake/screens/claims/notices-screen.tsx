"use client";

import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Badge } from "@/components/ui/badge";
import { useFakeStore } from "@/fake/store";
import type { ReviewAdjustment } from "@/fake/types";
import { formatDate, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useUrlFilters } from "@/lib/use-url-filters";
import { ClaimsMenu } from "./claims-menu";

const RESPONSES = ["未処理", "受け入れ", "再審査", "修正して再請求"] as const;
const GROUPS = ["項目", "理由", "医師"] as const;
const RESPONSE_VARIANT = {
  未処理: "pending",
  受け入れ: "secondary",
  再審査: "info",
  修正して再請求: "accent",
} as const;

/** S25 審査支払機関の通知（UC-073） */
export function NoticesScreen() {
  const { data, update } = useFakeStore();
  const { params, setParam } = useUrlFilters();
  const [dialog, setDialog] = useState<"再審査" | "結果" | "対応づけ" | null>(null);
  const [isPrinting, setIsPrinting] = useState(false);

  const isSummary = params.get("view") === "集計";
  const response = RESPONSES.find((r) => r === params.get("view")) ?? RESPONSES[0];
  const rows = data.reviewAdjustments.filter((a) => a.response === response);
  const selected = data.reviewAdjustments.find((a) => a.id === params.get("selected"));
  const patientOf = (a: ReviewAdjustment) => data.patients.find((p) => p.id === a.patientId);
  const patient = selected && patientOf(selected);

  function change(adjustment: ReviewAdjustment, values: Partial<ReviewAdjustment>) {
    update((d) => ({
      reviewAdjustments: d.reviewAdjustments.map((a) => (a.id === adjustment.id ? { ...a, ...values } : a)),
    }));
  }

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ通知"
      menu={
        <>
          <ClaimsMenu current="審査の通知" />
          {RESPONSES.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={data.reviewAdjustments.filter((a) => a.response === label).length}
              selected={!isSummary && response === label}
              onSelect={() => setParam("view", label)}
            />
          ))}
          <ListMenuItem
            label="減点の集計"
            count={data.reviewAdjustments.filter((a) => a.points < 0).length}
            selected={isSummary}
            onSelect={() => setParam("view", "集計")}
          />
        </>
      }
      panel={
        isSummary ? undefined : selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patient?.name ?? "対応するレセプトなし"}</h2>
              <p className="text-xs text-muted-foreground">
                {patient?.patientNumber}　{formatMonth(selected.month)}診療　{selected.payer}
              </p>
            </div>
            {selected.newInsurer && (
              <Notice tone="info" title="保険が変わっています">
                新しい保険：{selected.newInsurer}
                <br />
                審査支払機関が、請求先を振り替えています。
              </Notice>
            )}
            {selected.application && (
              <Notice
                tone={selected.application.status === "結果済" ? "done" : "info"}
                title={`再審査：${selected.application.status}`}
              >
                {selected.application.appliedOn && `${formatShortDate(selected.application.appliedOn)} に申し出`}
                {selected.application.result && `　${selected.application.result}`}
              </Notice>
            )}
            {!patient ? (
              <ActionGroup>
                <ActionItem onClick={() => setDialog("対応づけ")}>レセプトを選ぶ</ActionItem>
              </ActionGroup>
            ) : (
              <ActionGroup>
                <ActionItem
                  disabled={selected.application !== undefined}
                  onClick={() => change(selected, { response: "受け入れ" })}
                >
                  受け入れる
                </ActionItem>
                <ActionItem disabled={selected.application?.status === "結果済"} onClick={() => setDialog("再審査")}>
                  {selected.application ? "申出の内容を直す" : "再審査を求める"}
                </ActionItem>
                <ActionItem
                  disabled={selected.application !== undefined}
                  onClick={() => change(selected, { response: "修正して再請求" })}
                >
                  直して再請求する
                </ActionItem>
              </ActionGroup>
            )}
            {selected.application && (
              <ActionGroup>
                <ActionItem onClick={() => setIsPrinting(true)}>申出書を印刷</ActionItem>
                <ActionItem
                  disabled={selected.application.status !== "作成中"}
                  onClick={() =>
                    change(selected, {
                      application: { ...selected.application!, status: "申出中", appliedOn: data.now.slice(0, 10) },
                    })
                  }
                >
                  申し出たことにする
                </ActionItem>
                <ActionItem disabled={selected.application.status !== "申出中"} onClick={() => setDialog("結果")}>
                  結果を入れる
                </ActionItem>
              </ActionGroup>
            )}
          </>
        ) : (
          <EmptyPanel>一覧から通知を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      {isSummary ? (
        <Summary adjustments={data.reviewAdjustments.filter((a) => a.points < 0)} />
      ) : (
        <>
          <ScreenTitle title="審査支払機関の通知" note={`${response}　${rows.length}件`} />
          <DataTable
            rows={rows}
            title={(a) => patientOf(a)?.name ?? "対応するレセプトなし"}
            titleHeader="患者"
            detail={(a) => `${patientOf(a)?.patientNumber ?? ""}　${formatMonth(a.month)}診療`}
            selectedId={selected?.id}
            onSelect={(id) => setParam("selected", id)}
            empty={`${response}の通知はありません。`}
            columns={[
              { header: "通知", width: "w-40", cell: (a) => a.noticeType },
              { header: "項目", width: "w-36", cell: (a) => a.item },
              {
                header: "点数",
                width: "w-20",
                align: "right",
                cell: (a) =>
                  a.points === 0 ? "―" : <strong className="text-problem">{formatNumber(a.points)}</strong>,
              },
              { header: "理由", width: "w-1/4", wrap: true, cell: (a) => `${a.reasonCode}　${a.reason}` },
              {
                header: "対応",
                width: "w-32",
                cell: (a) => <Badge variant={RESPONSE_VARIANT[a.response]}>{a.response}</Badge>,
              },
            ]}
          />
        </>
      )}

      {selected && dialog === "再審査" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="再審査の申出"
          description={`${selected.item}　${formatNumber(selected.points)}点　${selected.reason}`}
          fields={[{ name: "argument", label: "再審査を求める理由", type: "textarea", required: true }]}
          initial={{ argument: selected.application?.argument ?? "" }}
          onSave={({ argument }) => {
            change(selected, {
              response: "再審査",
              application: { ...selected.application, status: selected.application?.status ?? "作成中", argument },
            });
            setDialog(null);
          }}
        />
      )}
      {selected && dialog === "結果" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="再審査の結果"
          fields={[
            {
              name: "result",
              label: "結果",
              type: "select",
              options: ["復活", "原審どおり", "取下げ済"],
              required: true,
            },
          ]}
          onSave={({ result }) => {
            change(selected, {
              application: {
                ...selected.application!,
                status: "結果済",
                result: result as NonNullable<ReviewAdjustment["application"]>["result"],
              },
            });
            setDialog(null);
          }}
        />
      )}
      {selected && dialog === "対応づけ" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="対応するレセプトを選ぶ"
          description={`${formatMonth(selected.month)}診療　${selected.payer}　${selected.item}`}
          fields={[
            {
              name: "patient",
              label: "患者",
              type: "search",
              options: data.patients.map((p) => `${p.patientNumber} ${p.name}`),
              required: true,
            },
          ]}
          onSave={({ patient: label }) => {
            change(selected, { patientId: data.patients.find((p) => label.startsWith(p.patientNumber))?.id });
            setDialog(null);
          }}
        />
      )}
      {selected && patient && (
        <PrintDialog
          open={isPrinting}
          onOpenChange={setIsPrinting}
          title="再審査の申出書"
          fileName={["再審査申出書", patient.patientNumber]}
        >
          <p className="text-center text-2xl font-bold tracking-widest">再審査申出書</p>
          <p className="text-right text-sm">
            {formatDate(data.now)}
            <br />
            {data.institution.name}
          </p>
          <PrintRows
            rows={[
              ["患者", `${patient.name}（${patient.patientNumber}）`],
              ["診療月", formatMonth(selected.month)],
              ["項目", selected.item],
              ["減点", `${formatNumber(selected.points)}点`],
              ["審査の理由", selected.reason],
            ]}
          />
          <div className="min-h-40 border border-neutral-400 px-3 py-2 text-sm whitespace-pre-wrap">
            <p className="mb-1 font-bold">再審査を求める理由</p>
            {selected.application?.argument}
          </div>
        </PrintDialog>
      )}
    </ListLayout>
  );
}

/** 減点を項目、理由、医師ごとにまとめ、翌月の点検に使う（BR-219） */
function Summary({ adjustments }: { adjustments: ReviewAdjustment[] }) {
  const [group, setGroup] = useState<(typeof GROUPS)[number]>("項目");
  const keyOf = (a: ReviewAdjustment) =>
    group === "項目" ? a.item : group === "理由" ? `${a.reasonCode}　${a.reason}` : a.doctor;
  const rows = [...new Set(adjustments.map(keyOf))]
    .map((key) => {
      const items = adjustments.filter((a) => keyOf(a) === key);
      return { id: key, count: items.length, points: items.reduce((sum, a) => sum + a.points, 0) };
    })
    .sort((a, b) => a.points - b.points);
  const largest = Math.min(...rows.map((r) => r.points));

  return (
    <>
      <ScreenTitle title="減点の集計" note={`${adjustments.length}件`}>
        <Chips label="まとめ方" options={GROUPS} value={group} onChange={setGroup} />
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(r) => r.id}
        titleHeader={group}
        columns={[
          { header: "件数", width: "w-20", align: "right", cell: (r) => r.count },
          { header: "点数", width: "w-24", align: "right", cell: (r) => formatNumber(r.points) },
          { header: "金額（1 点 10 円）", width: "w-36", align: "right", cell: (r) => formatYen(r.points * 10) },
          {
            header: "割合",
            width: "w-1/3",
            cell: (r) => (
              <span className="block h-3 rounded-r-sm bg-primary" style={{ width: `${(r.points / largest) * 100}%` }} />
            ),
          },
        ]}
      />
    </>
  );
}

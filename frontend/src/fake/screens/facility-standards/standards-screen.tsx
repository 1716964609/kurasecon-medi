"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Badge } from "@/components/ui/badge";
import { useFakeStore } from "@/fake/store";
import type { FacilityStandard } from "@/fake/types";
import { formatDate, formatShortDate } from "@/lib/format";
import { useUrlFilters } from "@/lib/use-url-filters";
import { calculationStartDate, daysUntil, judgeStandard, NOTICE_DAYS } from "./judge-standard";
import { StandardsMenu } from "./standards-menu";

const VIEWS = ["すべて", "基準を外れている", "期限が近い", "届出の途中"] as const;
const JUDGEMENT_VARIANT = { 適合: "done", 一時的変動: "pending", 不適合: "problem" } as const;
const STATUS_VARIANT = {
  準備中: "outline",
  審査中: "info",
  受理: "secondary",
  停止中: "problem",
  辞退: "outline",
} as const;

/** S26 施設基準（UC-055、UC-056） */
export function StandardsScreen() {
  const { data, update } = useFakeStore();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [dialog, setDialog] = useState<"対応" | "受理" | "補正" | "辞退" | "提出" | null>(null);
  const [isPrinting, setIsPrinting] = useState(false);

  const today = data.now.slice(0, 10);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const nextTask = (s: FacilityStandard) =>
    s.tasks.filter((t) => !t.isDone).sort((a, b) => a.dueOn.localeCompare(b.dueOn))[0];
  const isActive = (s: FacilityStandard) => s.status === "受理" || s.status === "停止中";
  const isIn = (s: FacilityStandard, name: (typeof VIEWS)[number]) => {
    switch (name) {
      case "すべて":
        return true;
      case "基準を外れている":
        return isActive(s) && judgeStandard(s) !== "適合";
      case "期限が近い": {
        const task = nextTask(s);
        return task !== undefined && daysUntil(today, task.dueOn) <= NOTICE_DAYS;
      }
      case "届出の途中":
        return s.status === "準備中" || s.status === "審査中";
    }
  };
  const rows = data.facilityStandards.filter((s) => isIn(s, view));
  const selected = data.facilityStandards.find((s) => s.id === params.get("selected"));
  const judgement = selected && judgeStandard(selected);
  const task = selected && nextTask(selected);

  function change(values: Partial<FacilityStandard>) {
    update((d) => ({
      facilityStandards: d.facilityStandards.map((s) => (s.id === selected!.id ? { ...s, ...values } : s)),
    }));
    setDialog(null);
  }

  return (
    <ListLayout
      title="施設基準"
      panelLabel="選んだ施設基準"
      menu={
        <>
          <StandardsMenu current="施設基準の一覧" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={data.facilityStandards.filter((s) => isIn(s, label)).length}
              selected={view === label}
              onSelect={() => setParam("view", label)}
            />
          ))}
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-base font-bold">{selected.name}</h2>
              <p className="text-xs text-muted-foreground">
                {selected.form}
                {selected.receptionNumber && `　${selected.receptionNumber}`}
                {selected.startDate && (
                  <>
                    <br />
                    {formatShortDate(selected.startDate)} から算定
                  </>
                )}
              </p>
            </div>
            {selected.criterion && isActive(selected) && judgement === "一時的変動" && (
              <Notice tone="pending" title="一時的な変動です">
                1 割以内なので、3 か月までは届出がいりません。今は {selected.criterion.monthsOutside} か月目です。
              </Notice>
            )}
            {isActive(selected) && judgement === "不適合" && (
              <Notice tone="problem" title="基準を満たしていません">
                対応を決めてください。変更の届出を出すと、条件を満たさない加算は止まります。
              </Notice>
            )}
            {selected.status === "準備中" && judgement !== "適合" && (
              <Notice tone="problem" title="実績が足りません">
                {selected.criterion!.name}があと{" "}
                {Math.abs(Number((selected.criterion!.threshold - selected.criterion!.value).toFixed(1)))}
                {selected.criterion!.unit} 足りないので、まだ提出できません。
              </Notice>
            )}
            {selected.returnedReason && (
              <Notice tone="pending" title="補正か不受理">
                {selected.returnedReason}
              </Notice>
            )}
            {task && daysUntil(today, task.dueOn) <= NOTICE_DAYS && (
              <Notice
                tone="pending"
                title={`${task.name}まで あと ${daysUntil(today, task.dueOn)} 日`}
                action="提出した"
                onAction={() =>
                  change({ tasks: selected.tasks.map((t) => (t.id === task.id ? { ...t, isDone: true } : t)) })
                }
              >
                期限は {formatShortDate(task.dueOn)}
                {task.graceUntil && `、猶予は ${formatShortDate(task.graceUntil)} まで`}です。
              </Notice>
            )}
            <ActionGroup>
              {isActive(selected) && (
                <ActionItem disabled={judgement === "適合"} onClick={() => setDialog("対応")}>
                  対応を選ぶ
                </ActionItem>
              )}
              {selected.status === "準備中" && (
                <ActionItem disabled={judgement !== "適合"} onClick={() => setDialog("提出")}>
                  提出したことにする
                </ActionItem>
              )}
              {selected.status === "審査中" && (
                <>
                  <ActionItem onClick={() => setDialog("受理")}>受理を登録</ActionItem>
                  <ActionItem onClick={() => setDialog("補正")}>補正、不受理</ActionItem>
                </>
              )}
              <ActionItem onClick={() => setIsPrinting(true)}>届出の様式を印刷</ActionItem>
              {selected.form === "様式9" && (
                <ActionItem onClick={() => router.push("/facility-standards/form-9")}>様式9 を開く</ActionItem>
              )}
            </ActionGroup>
            {isActive(selected) && (
              <ActionGroup>
                <ActionItem onClick={() => setDialog("辞退")}>算定をやめる（辞退）</ActionItem>
              </ActionGroup>
            )}
          </>
        ) : (
          <EmptyPanel>一覧から施設基準を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle
        title={view === "すべて" ? "施設基準の一覧" : view}
        note={`${rows.length}件　基準値と実績は見本です`}
      />
      <DataTable
        rows={rows}
        title={(s) => s.name}
        titleHeader="施設基準"
        detail={(s) => s.form}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        empty="当てはまる施設基準はありません。"
        columns={[
          { header: "届出", width: "w-22", cell: (s) => <Badge variant={STATUS_VARIANT[s.status]}>{s.status}</Badge> },
          {
            header: "実績",
            width: "w-60",
            cell: (s) =>
              s.criterion ? (
                <>
                  {s.criterion.name}{" "}
                  <strong>
                    {s.criterion.value}
                    {s.criterion.unit}
                  </strong>
                  <span className="text-xs text-muted-foreground">
                    　基準 {s.criterion.threshold}
                    {s.criterion.unit}
                    {s.criterion.comparison}
                  </span>
                </>
              ) : (
                "―"
              ),
          },
          {
            header: "判断",
            width: "w-28",
            cell: (s) => <Badge variant={JUDGEMENT_VARIANT[judgeStandard(s)]}>{judgeStandard(s)}</Badge>,
          },
          { header: "対応", width: "w-24", cell: (s) => s.response ?? "―" },
          {
            header: "次の期限",
            width: "w-24",
            cell: (s) => {
              const next = nextTask(s);
              return next ? formatShortDate(next.dueOn) : "―";
            },
          },
        ]}
      />

      {selected && dialog === "対応" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="対応を選ぶ"
          description={selected.name}
          fields={[
            {
              name: "response",
              label: "対応",
              type: "select",
              options: judgement === "一時的変動" ? ["経過観察", "改善", "変更届"] : ["改善", "変更届"],
              required: true,
            },
            { name: "dueOn", label: "期限", type: "date", required: true },
          ]}
          initial={{ response: selected.response ?? "", dueOn: `${today.slice(0, 7)}-31` }}
          note={({ response }) =>
            response === "変更届" && <Notice tone="info">届け出た月の次の月から、新しい入院料に切り替わります。</Notice>
          }
          onSave={({ response, dueOn }) =>
            change({
              response: response as FacilityStandard["response"],
              tasks: [
                ...selected.tasks,
                { id: String(selected.tasks.length + 1), name: response, dueOn, isDone: false },
              ],
            })
          }
        />
      )}
      {selected && dialog === "提出" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="届出を提出"
          description="届出書と資料の写しは、医療機関に保存してください。"
          fields={[{ name: "submittedOn", label: "提出日", type: "date", required: true }]}
          initial={{ submittedOn: today }}
          onSave={({ submittedOn }) => change({ status: "審査中", submittedOn, returnedReason: undefined })}
        />
      )}
      {selected && dialog === "受理" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="受理を登録"
          fields={[
            { name: "receptionNumber", label: "受理番号", required: true },
            { name: "receivedOn", label: "受理日", type: "date", required: true },
          ]}
          initial={{ receivedOn: today }}
          note={({ receivedOn }) =>
            receivedOn && <Notice tone="info">{formatDate(calculationStartDate(receivedOn))} から算定できます。</Notice>
          }
          onSave={({ receptionNumber, receivedOn }) =>
            change({ status: "受理", receptionNumber, receivedOn, startDate: calculationStartDate(receivedOn) })
          }
        />
      )}
      {selected && dialog === "補正" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="補正、不受理"
          description="「準備中」に戻します。算定は始まりません。"
          fields={[{ name: "reason", label: "理由", type: "textarea", required: true }]}
          onSave={({ reason }) => change({ status: "準備中", returnedReason: reason, submittedOn: undefined })}
        />
      )}
      {selected && dialog === "辞退" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="算定をやめる"
          description={`${selected.name}の辞退届を出し、関係する算定を止めます。`}
          fields={[{ name: "submittedOn", label: "辞退届の提出日", type: "date", required: true }]}
          initial={{ submittedOn: today }}
          action="辞退する"
          onSave={({ submittedOn }) => change({ status: "辞退", submittedOn })}
        />
      )}
      {selected && (
        <PrintDialog
          open={isPrinting}
          onOpenChange={setIsPrinting}
          title="届出の様式"
          fileName={["施設基準の届出書", selected.name]}
        >
          <p className="text-center text-xl font-bold">施設基準に係る届出書（見本）</p>
          <p className="text-right text-sm">
            {formatDate(today)}
            <br />
            {data.institution.name}
          </p>
          <PrintRows
            rows={[
              ["施設基準", selected.name],
              ["様式", selected.form],
              ...(selected.criterion
                ? ([
                    ["実績の期間", selected.criterion.period],
                    [selected.criterion.name, `${selected.criterion.value}${selected.criterion.unit}`],
                    [
                      "基準",
                      `${selected.criterion.threshold}${selected.criterion.unit}${selected.criterion.comparison}`,
                    ],
                  ] as [string, string][])
                : []),
            ]}
          />
        </PrintDialog>
      )}
    </ListLayout>
  );
}

"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { FacilityStandardsQuery } from "@/gql/graphql";
import { addMonths, formatMonth, formatShortDate } from "@/lib/format";
import { useAllWards } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { useUrlFilters } from "@/lib/use-url-filters";
import { AcceptedDialog, FilingInputDialog, TaskDialog } from "./register-dialogs";
import { StandardPanel } from "./standard-panel";
import { describeThreshold, describeValue, MARKS, STANDARDS, STATUS_VARIANT, type Standard } from "./standards";
import { StandardsMenu } from "./standards-menu";

const RECALCULATE = graphql(`
  mutation RecalculateFacilityCriteria($yearMonth: String!) {
    recalculateFacilityCriteria(yearMonth: $yearMonth) {
      mark
    }
  }
`);

const VIEWS = ["すべて", "基準を外れている", "未確認", "期限が近い", "届出の途中"] as const;
type View = (typeof VIEWS)[number];

/** S26 施設基準（UC-055、UC-056） */
export function StandardsScreen() {
  const now = useNow();
  return now && <Standards today={now.slice(0, 10)} />;
}

function Standards({ today }: { today: string }) {
  const router = useRouter();
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const { params, setParam } = useUrlFilters();
  const wards = useAllWards();
  const [dialog, setDialog] = useState<"届出" | "受理済み" | "用件" | null>(null);
  const close = () => setDialog(null);
  // 実績は、毎月 1 日に前の月の分を計算する
  const month = params.get("month") ?? addMonths(`${today.slice(0, 7)}-01`, -1).slice(0, 7);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const query = useData(STANDARDS, { yearMonth: month });

  const all = query.data ? toRows(query.data, wards) : [];
  const isIn = ({ status, mark, dueSoon }: (typeof all)[number], name: View) => {
    switch (name) {
      case "すべて":
        return true;
      case "基準を外れている":
        return mark === "黄" || mark === "赤";
      case "未確認":
        return mark === "灰";
      case "期限が近い":
        return dueSoon.length > 0;
      case "届出の途中":
        return status === "準備中" || status === "審査中";
    }
  };
  const rows = all.filter((row) => isIn(row, view));
  const selected = all.find(({ id }) => id === params.get("selected"));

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
              count={query.data && all.filter((row) => isIn(row, label)).length}
              selected={view === label}
              onSelect={() => setParam("view", label)}
            />
          ))}
        </>
      }
      filters={
        <Input
          type="month"
          aria-label="実績の月"
          className="bg-background"
          value={month}
          onChange={(event) => event.target.value && setParam("month", event.target.value)}
        />
      }
      panel={
        selected ? (
          <StandardPanel
            key={selected.id}
            row={selected}
            month={month}
            today={today}
            onAddTask={() => setDialog("用件")}
            onOpenForm9={() =>
              router.push(`/facility-standards/form-9?month=${month}&ward=${selected.standard.wardId ?? ""}`)
            }
          />
        ) : (
          <>
            <EmptyPanel>一覧から施設基準を選ぶと、ここに操作が出ます。</EmptyPanel>
            <ActionGroup>
              <ActionItem
                disabled={isSending}
                title="遅れて入った記録を、この月の実績に反映します"
                onClick={() => submit(() => act(RECALCULATE, { yearMonth: month }))}
              >
                {formatMonth(month)}の実績を計算し直す
              </ActionItem>
              <ActionItem onClick={() => setDialog("用件")}>届出の用件を登録</ActionItem>
            </ActionGroup>
            <Refusal reasons={reasons} />
          </>
        )
      }
    >
      <ScreenTitle
        title={view === "すべて" ? "施設基準の一覧" : view}
        note={query.data && `${rows.length}件　${formatMonth(month)}の実績`}
      >
        <Button variant="secondary" onClick={() => setDialog("受理済み")}>
          受理済みを登録
        </Button>
        <Button onClick={() => setDialog("届出")}>届出を準備する</Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ standard }) => standard.name}
            titleHeader="施設基準"
            detail={({ standard, wardName }) => [standard.notation, wardName].filter(Boolean).join("　")}
            selectedId={selected?.id}
            onSelect={(id) => setParam("selected", id)}
            empty="当てはまる施設基準はありません。"
            columns={[
              {
                header: "届出",
                width: "w-20",
                cell: ({ status }) => status && <Badge variant={STATUS_VARIANT[status]}>{status}</Badge>,
              },
              {
                header: "実績",
                width: "w-52",
                wrap: true,
                cell: ({ criteria }) =>
                  criteria.length === 0
                    ? "―"
                    : criteria.map(({ criterion, result }) => (
                        <span key={criterion.id} className="block">
                          {criterion.name} <strong>{describeValue(result)}</strong>
                          <span className="text-xs text-muted-foreground">　基準 {describeThreshold(criterion)}</span>
                        </span>
                      )),
              },
              {
                header: "判断と対応",
                width: "w-28",
                cell: ({ mark, criteria }) =>
                  mark ? (
                    <>
                      <Badge variant={MARKS[mark].variant}>{MARKS[mark].label}</Badge>
                      <span className="mt-0.5 block text-xs text-muted-foreground">
                        {[...new Set(criteria.flatMap(({ result }) => result?.decision ?? []))].join("、")}
                      </span>
                    </>
                  ) : (
                    "―"
                  ),
              },
              {
                header: "次の期限",
                width: "w-22",
                cell: ({ tasks }) => (tasks[0] ? formatShortDate(tasks[0].dueOn) : "―"),
              },
            ]}
          />
        )}
      </Loaded>
      {dialog === "届出" && (
        <FilingInputDialog
          today={today}
          onSaved={(id) => {
            setParam("selected", String(id));
            close();
          }}
          onClose={close}
        />
      )}
      {dialog === "受理済み" && <AcceptedDialog today={today} onClose={close} />}
      {dialog === "用件" && (
        <TaskDialog
          standards={all.map(({ standard }) => standard)}
          standardId={selected?.standard.id}
          onClose={close}
        />
      )}
    </ListLayout>
  );
}

/** 台帳の 1 行に、その月の実績と、残っている用件を付ける */
function toRows(data: FacilityStandardsQuery, wards: ReturnType<typeof useAllWards>) {
  const noticed = new Map(data.facilityTaskNotices.map(({ task, daysLeft }) => [task.id, daysLeft]));
  return data.facilityStandards.map((standard: Standard) => {
    const status = data.facilityCriteriaStatus.find((row) => row.standard.id === standard.id);
    const tasks = data.facilityTasks
      .filter(({ facilityStandardId }) => facilityStandardId === standard.id)
      .sort((a, b) => a.dueOn.localeCompare(b.dueOn));
    return {
      id: String(standard.id),
      standard,
      status: standard.status,
      wardName: wards.find(({ ward }) => ward.id === standard.wardId)?.ward.name,
      mark: status?.mark,
      criteria: status?.criteria ?? [],
      tasks,
      dueSoon: tasks.flatMap((task) => {
        const daysLeft = noticed.get(task.id);
        return daysLeft === undefined ? [] : [{ task, daysLeft }];
      }),
    };
  });
}

export type StandardRow = ReturnType<typeof toRows>[number];

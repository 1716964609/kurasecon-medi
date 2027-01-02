"use client";

import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useHintsStarted } from "@/features/hints/hint";
import { ResultImportDialog } from "@/features/lab-results/import-dialog";
import type { OrderKind } from "@/features/orders/order-view";
import { graphql } from "@/gql";
import { useDoctors, useWards } from "@/lib/masters";
import { useAction } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { APPROVE_ALL } from "./confirmations";
import { LabelPrintDialog, usePrintedTasks, usePrintLabels, type LabelSheet } from "./injection-labels";
import { RequestPanel } from "./request-panel";
import { CONFIRMED_KINDS, OUTPATIENT, useRequestRows, VIEWS, type RequestRow, type View } from "./request-rows";

const ACCEPT = graphql(`
  mutation AcceptOrders($ids: [Long!]!) {
    acceptOrders(ids: $ids) {
      doctorName
    }
  }
`);

const ORDER_KINDS: OrderKind[] = [
  "処方",
  "注射",
  "検体検査",
  "生体検査",
  "照射",
  "リハビリ",
  "食事",
  "会計依頼",
  "輸血",
];
const HINT_VIEW = "算定の確認" satisfies View;
const KINDS = [...ORDER_KINDS, ...CONFIRMED_KINDS];

/** 日を選んで見るもの。ほかは、日によらず未処理のものをすべて見せる */
const DAILY_VIEWS: View[] = ["検査と照射", "注射ラベル"];
/** まとめて処理できるもの */
const CHECKABLE_VIEWS: View[] = ["承認待ち", "受諾待ち", "注射ラベル"];

const STATUS_VARIANT: Record<string, React.ComponentProps<typeof Badge>["variant"]> = {
  未承認: "pending",
  取消未承認: "pending",
  受付前: "outline",
  受付済: "accent",
  実施済: "done",
  印刷済: "done",
  予定日超過: "problem",
  下書き: "pending",
  表示中: "pending",
  返事待ち: "pending",
  返事あり: "accent",
};

/** S17 依頼（UC-046、UC-047、UC-048、UC-051、UC-076、UC-083、UC-091、UC-092） */
export function RequestsScreen() {
  const now = useNow();
  return now && <Requests today={now.slice(0, 10)} />;
}

function Requests({ today }: { today: string }) {
  const act = useAction();
  const printLabels = usePrintLabels();
  const { isSending, reasons, submit, clear } = useSubmit();
  const { params, setParam } = useUrlFilters();
  const [checked, setChecked] = useState<string[]>([]);
  const [printing, setPrinting] = useState<LabelSheet[]>([]);
  const [isImporting, setIsImporting] = useState(false);
  const isDoctor = useMe()?.staff.role === "医師";
  const doctors = useDoctors(today);
  const wards = useWards(today);

  const usesHints = useHintsStarted(today);
  const views = VIEWS.filter((v) => v !== HINT_VIEW || usesHints);
  const view = views.find((v) => v === params.get("view")) ?? VIEWS[0];
  const date = params.get("date") ?? today;
  const kind = params.get("kind") ?? ALL;
  const doctorId = params.get("doctor") ?? ALL;
  const place = params.get("ward") ?? ALL;
  const query = useRequestRows(date, { usesHints, isDoctor });

  const candidates = (query.data ?? [])
    .filter((row) => kind === ALL || row.kind === kind)
    .filter((row) => doctorId === ALL || String(row.doctorId) === doctorId)
    .filter((row) => place === ALL || row.place === place);
  const rows = candidates.filter((row) => row.view === view);
  const selected = rows.find((row) => row.id === params.get("selected"));
  const targets = rows.filter((row) => checked.includes(row.id));
  const labelPatients = view === "注射ラベル" ? rows.map((row) => row.patient.id) : [];
  const printedTasks = usePrintedTasks(labelPatients, date);
  const isPrinted = (row: RequestRow) => row.type === "投与" && printedTasks.has(row.task.task.id);
  // 職員が入力したものは医師が承認し、医師が入力したものは職員が受諾する（BR-113）
  const canProcess = view === "承認待ち" ? isDoctor : view === "受諾待ち" && !isDoctor;

  function show(name: string, value: string | null) {
    setChecked([]);
    clear();
    setParam(name, value);
  }

  const process = (items: RequestRow[]) =>
    submit(async () => {
      const orderIds = items.flatMap((row) => (row.type === "オーダー" ? [row.request.request.order.id] : []));
      const confirmationRequestIds = items.flatMap((row) => ("confirmation" in row ? [row.confirmation.id] : []));
      await (view === "受諾待ち"
        ? act(ACCEPT, { ids: orderIds })
        : act(APPROVE_ALL, { orderIds, confirmationRequestIds }));
      setChecked([]);
    });

  const print = (items: RequestRow[]) =>
    submit(async () => {
      const tasks = items.flatMap((row) =>
        row.type === "投与" ? [{ patientId: row.patient.id, taskId: row.task.task.id }] : [],
      );
      setPrinting(await printLabels(tasks, date));
      setChecked([]);
    });

  return (
    <ListLayout
      title="依頼"
      panelLabel="選んだ依頼"
      menu={views.map((label) => (
        <ListMenuItem
          key={label}
          label={label}
          count={query.data && candidates.filter((row) => row.view === label).length}
          selected={view === label}
          onSelect={() => show("view", label)}
        />
      ))}
      filters={
        <>
          <FilterSelect label="種類" value={kind} options={KINDS} onChange={(value) => show("kind", value)} />
          <FilterSelect label="担当医" value={doctorId} options={doctors} onChange={(value) => show("doctor", value)} />
          <FilterSelect
            label="場所"
            value={place}
            options={[OUTPATIENT, ...wards.map(({ label }) => label)]}
            onChange={(value) => show("ward", value)}
          />
        </>
      }
      panel={
        selected ? (
          <RequestPanel
            key={selected.id}
            row={selected}
            isDoctor={isDoctor}
            isPrinted={isPrinted(selected)}
            isSending={isSending}
            today={today}
            submit={submit}
            onProcess={() => process([selected])}
            onPrint={() => print([selected])}
          />
        ) : (
          <EmptyPanel>一覧から依頼を選ぶと、ここに内容が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle title={view} note={query.data && `${rows.length}件`}>
        {DAILY_VIEWS.includes(view) && (
          <Input
            type="date"
            aria-label="日付"
            className="w-38"
            value={date}
            onChange={(event) =>
              event.target.value && show("date", event.target.value === today ? null : event.target.value)
            }
          />
        )}
        {canProcess && (
          <Button disabled={targets.length === 0 || isSending} onClick={() => process(targets)}>
            まとめて{view === "承認待ち" ? "承認" : "受諾"}
          </Button>
        )}
        {view === "検査と照射" && (
          <Button variant="secondary" onClick={() => setIsImporting(true)}>
            結果のファイルを取り込む
          </Button>
        )}
        {view === "注射ラベル" && (
          <Button disabled={targets.length === 0 || isSending} onClick={() => print(targets)}>
            ラベルを印刷
          </Button>
        )}
      </ScreenTitle>
      <div className="mb-3 empty:hidden">
        <Refusal reasons={reasons} />
      </div>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={(row) => row.patient.name}
            titleHeader="患者"
            number={(row) => row.patient.patientNumber}
            selectedId={selected?.id}
            onSelect={(id) => {
              clear();
              setParam("selected", id);
            }}
            checked={CHECKABLE_VIEWS.includes(view) && (canProcess || view === "注射ラベル") ? checked : undefined}
            onCheck={setChecked}
            empty="依頼はありません。"
            columns={[
              { header: "種類", width: "w-22", cell: (row) => <strong>{row.kind}</strong> },
              { header: "内容", width: "w-1/3", wrap: true, cell: (row) => row.text },
              { header: "日付", width: "w-32", wrap: true, cell: (row) => row.date ?? "―" },
              {
                header: "状態",
                width: "w-26",
                cell: (row) => {
                  const status = isPrinted(row) ? "印刷済" : row.status;
                  return <Badge variant={STATUS_VARIANT[status] ?? "secondary"}>{status}</Badge>;
                },
              },
            ]}
          />
        )}
      </Loaded>
      {isImporting && <ResultImportDialog onClose={() => setIsImporting(false)} />}
      {printing.length > 0 && <LabelPrintDialog sheets={printing} onClose={() => setPrinting([])} />}
    </ListLayout>
  );
}

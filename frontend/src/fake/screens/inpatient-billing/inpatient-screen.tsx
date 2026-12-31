"use client";

import { useRouter } from "next/navigation";
import { useEffect, useEffectEvent, useState } from "react";
import { DataTable } from "@/components/data-table";
import { OptionSelect } from "@/components/form";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { CostCalendar } from "@/fake/types";
import { BillingMenu } from "@/fake/screens/billing/billing-menu";
import { InvoiceDialog } from "@/fake/screens/billing/invoice-dialog";
import { InvoicePrintDialog } from "@/fake/screens/billing/invoice-prints";
import { bedLabel } from "@/fake/screens/wards/stay";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { matchesSearch } from "@/lib/search";
import { useUrlFilters } from "@/lib/use-url-filters";
import { calculateTotals, INVOICE_STATES, invoiceState, openProblemsOf } from "./totals";
import { useCalendars } from "./use-calendars";

/** S19 入院計算（UC-066） */
export function InpatientScreen() {
  const { data } = useFakeStore();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [checked, setChecked] = useState<string[]>([]);
  const [batch, setBatch] = useState<CostCalendar[] | null>(null);
  const [openInvoiceId, setOpenInvoiceId] = useState<string | null>(null);
  const [isPrinting, setIsPrinting] = useState(false);

  const months = [...new Set(data.costCalendars.map((c) => c.month))].sort().reverse();
  const month = params.get("month") ?? months[0];
  const candidates = data.costCalendars
    .filter((c) => c.month === month)
    .map((calendar) => {
      const stay = data.hospitalizations.find((h) => h.id === calendar.hospitalizationId)!;
      const patient = data.patients.find((p) => p.id === stay.patientId)!;
      const invoice = data.invoices.find((i) => i.costCalendarId === calendar.id);
      return {
        id: calendar.id,
        calendar,
        stay,
        patient,
        invoice,
        state: invoiceState(data, calendar, invoice),
        totals: calculateTotals(data, calendar, patient),
      };
    })
    .filter(({ patient }) => matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana));
  // 初めは、件数のある最初の状態を開く
  const view =
    INVOICE_STATES.find((s) => s === params.get("view")) ??
    INVOICE_STATES.find((s) => candidates.some((c) => c.state === s)) ??
    INVOICE_STATES[0];
  const rows = candidates.filter((c) => c.state === view);
  const selected = candidates.find((c) => c.id === params.get("selected"));
  const targets = rows.filter((row) => checked.includes(row.id));
  const isCreated = view === "請求作成済み";

  return (
    <ListLayout
      title="会計"
      panelLabel="選んだ患者"
      menu={
        <>
          <BillingMenu current="入院計算" />
          {INVOICE_STATES.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={candidates.filter((c) => c.state === label).length}
              selected={view === label}
              onSelect={() => {
                setChecked([]);
                setParam("view", label);
              }}
            />
          ))}
        </>
      }
      filters={
        <>
          <Input
            type="search"
            aria-label="患者を探す"
            placeholder="患者番号、氏名"
            className="bg-background"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <OptionSelect
            id="month"
            label="診療月"
            value={formatMonth(month)}
            options={months.map(formatMonth)}
            className="bg-background"
            onChange={(value) => {
              setChecked([]);
              setParam(
                "month",
                months.find((m) => formatMonth(m) === value)!,
              );
            }}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{selected.patient.name}</h2>
              <p className="text-xs text-muted-foreground">
                {selected.patient.patientNumber}　{bedLabel(data, selected.stay.roomId, selected.stay.bed)}
              </p>
              <p className="mt-2 text-right text-xl font-bold">{formatYen(selected.totals.total)}</p>
              <p className="text-right text-xs text-muted-foreground">{selected.invoice ? "請求額" : "概算"}</p>
            </div>
            <ActionGroup>
              <ActionItem onClick={() => router.push(`/billing/inpatient/${selected.stay.id}/${month}`)}>
                コストカレンダーを開く
              </ActionItem>
              <ActionItem disabled={!selected.invoice} onClick={() => setOpenInvoiceId(selected.invoice!.id)}>
                請求と領収
              </ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patient.id}/billing`)}>
                患者の会計を開く
              </ActionItem>
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から患者を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={`${formatMonth(month)}の入院計算`} note={`${view}　${rows.length}件`}>
        {isCreated ? (
          <Button disabled={targets.length === 0} onClick={() => setIsPrinting(true)}>
            請求書を印刷
          </Button>
        ) : (
          <Button disabled={targets.length === 0} onClick={() => setBatch(targets.map((t) => t.calendar))}>
            まとめて請求を作る
          </Button>
        )}
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(row) => row.patient.name}
        titleHeader="患者"
        detail={(row) => row.patient.patientNumber}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        checked={checked}
        onCheck={setChecked}
        empty={`${view}のものはありません。`}
        columns={[
          { header: "病床", width: "w-32", cell: (row) => bedLabel(data, row.stay.roomId, row.stay.bed) },
          {
            header: "入院と退院",
            width: "w-40",
            cell: (row) =>
              `${formatShortDate(row.stay.admittedOn!)}～${row.stay.dischargedOn ? formatShortDate(row.stay.dischargedOn) : ""}`,
          },
          {
            header: "合計点数",
            width: "w-24",
            align: "right",
            cell: (row) => formatNumber(row.totals.points),
          },
          { header: "概算", width: "w-26", align: "right", cell: (row) => formatYen(row.totals.total) },
          {
            header: "問題",
            width: "w-28",
            cell: (row) => <ProblemMarks calendar={row.calendar} />,
          },
        ]}
      />
      {batch && (
        <BatchDialog
          calendars={batch}
          onClose={() => {
            setBatch(null);
            setChecked([]);
          }}
        />
      )}
      <InvoiceDialog invoiceId={openInvoiceId} onClose={() => setOpenInvoiceId(null)} />
      <InvoicePrintDialog
        kind={isPrinting ? "請求書" : null}
        invoices={targets.flatMap((target) => target.invoice ?? [])}
        onClose={() => setIsPrinting(false)}
      />
    </ListLayout>
  );
}

function ProblemMarks({ calendar }: { calendar: CostCalendar }) {
  const open = openProblemsOf(calendar);
  const red = open.filter((p) => p.severity === "赤").length;
  const others = open.length - red + calendar.conflicts.filter((c) => !c.resolution).length;
  return (
    <span className="flex gap-1">
      {red > 0 && <Badge variant="problem">確定不可 {red}</Badge>}
      {others > 0 && <Badge variant="pending">確認 {others}</Badge>}
    </span>
  );
}

/** まとめて請求を作る。1 件ずつ進め、失敗しても続ける（UC-066 の A2、A3） */
function BatchDialog({ calendars, onClose }: { calendars: CostCalendar[]; onClose: () => void }) {
  const { data } = useFakeStore();
  const { createInvoices } = useCalendars();
  const [results, setResults] = useState<{ id: string; reason?: string }[]>([]);
  const [isStopped, setIsStopped] = useState(false);
  const isDone = isStopped || results.length === calendars.length;

  const createNext = useEffectEvent(() => {
    const [result] = createInvoices([calendars[results.length]]);
    setResults([...results, result]);
  });
  useEffect(() => {
    if (isDone) return;
    const timer = setTimeout(createNext, 400);
    return () => clearTimeout(timer);
  }, [isDone, results.length]);

  const nameOf = (id: string) => {
    const stay = data.hospitalizations.find((h) => h.id === calendars.find((c) => c.id === id)?.hospitalizationId);
    return data.patients.find((p) => p.id === stay?.patientId)?.name;
  };
  const succeeded = results.filter((r) => !r.reason).length;

  return (
    <Dialog open onOpenChange={(open) => !open && isDone && onClose()}>
      <DialogContent showCloseButton={false}>
        <DialogHeader>
          <DialogTitle>まとめて請求を作る</DialogTitle>
          <DialogDescription>
            {isDone
              ? `${succeeded} 件を作りました。${results.length - succeeded > 0 ? `${results.length - succeeded} 件は作れませんでした。` : ""}`
              : `${results.length} / ${calendars.length} 件`}
          </DialogDescription>
        </DialogHeader>
        <div
          role="progressbar"
          aria-label="進み具合"
          aria-valuenow={results.length}
          aria-valuemax={calendars.length}
          className="h-2 overflow-hidden rounded-full bg-muted"
        >
          <div
            className="h-full rounded-full bg-primary transition-[width]"
            style={{ width: `${(results.length / calendars.length) * 100}%` }}
          />
        </div>
        <ul className="max-h-72 divide-y overflow-y-auto rounded-lg bg-muted px-4 py-1">
          {results.map((result) => (
            <li key={result.id} className="flex items-center justify-between gap-3 py-2">
              <span className="font-bold">{nameOf(result.id)}</span>
              {result.reason ? (
                <span className="text-problem">{result.reason}</span>
              ) : (
                <Badge variant="done">作成済み</Badge>
              )}
            </li>
          ))}
          {isStopped && calendars.length > results.length && (
            <li className="py-2 text-muted-foreground">
              残りの {calendars.length - results.length} 件は、中断しました。
            </li>
          )}
        </ul>
        <DialogFooter>
          {isDone ? (
            <Button onClick={onClose}>閉じる</Button>
          ) : (
            <Button variant="secondary" onClick={() => setIsStopped(true)}>
              中断する
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

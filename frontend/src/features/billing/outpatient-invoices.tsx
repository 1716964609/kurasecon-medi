"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { PendingMachinePaymentsQuery } from "@/gql/graphql";
import { addDays, formatDateTime, formatPeriod, formatShortDate, toLocal } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useUrlFilters } from "@/lib/use-url-filters";
import { BillingMenu } from "./billing-menu";
import { ExportDialog } from "./export-dialog";
import { invoiceColumns } from "./invoice-columns";
import { MACHINE_POLL_SECONDS, PENDING_PAYMENTS } from "./machine-payments";
import { PaymentDialog, type Paying } from "./payment-dialog";

const BILLINGS = graphql(`
  query OutpatientBillings($from: Date!, $to: Date!) {
    outpatientBillings(from: $from, to: $to) {
      state
      redProblems
      accounting {
        id
      }
      session {
        id
        scheduledAt
      }
      patient {
        id
        patientNumber
        name
        kana
      }
      invoice {
        ...InvoiceFields
      }
    }
  }
`);

const INVOICE_SESSIONS = graphql(`
  query InvoiceSessions($patientId: Long!) {
    patientInvoices(patientId: $patientId) {
      invoice {
        invoice {
          id
        }
      }
      session {
        id
        scheduledAt
      }
    }
  }
`);

const MAX_DAYS = 31;
const EXCLUDED = "回収対象外";
const UNFINISHED = "会計が未確定";
const AT_MACHINE = "精算機の支払い待ち";
const VIEWS = [
  { label: UNFINISHED, states: ["未確定", "要再確定"] },
  { label: "未収あり", states: ["未収"] },
  { label: "過入あり", states: ["過入"] },
  { label: "満額領収済み", states: ["全額領収"] },
  { label: EXCLUDED, states: [EXCLUDED] },
];

/** S21 のうち外来。受診日の期間で、患者を横断して見る（UC-061 の BR-281） */
export function OutpatientInvoices({ today, scopeFilter }: { today: string; scopeFilter: React.ReactNode }) {
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [isExporting, setIsExporting] = useState(false);
  // 領収すると一覧の行が移るので、選んだ行とは別に持つ。続けて印刷できるようにする
  const [paying, setPaying] = useState<Paying | null>(null);
  const from = params.get("from") ?? `${today.slice(0, 7)}-01`;
  const to = params.get("to") ?? today;
  const query = useData(BILLINGS, { from, to }, { pollSeconds: 30 });
  const pending = useData(PENDING_PAYMENTS, {}, { pollSeconds: MACHINE_POLL_SECONDS });

  const isFound = ({ patient }: { patient: { patientNumber: string; name: string; kana: string } }) =>
    matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana);
  const all = (query.data?.outpatientBillings ?? []).filter(isFound).map((row) => ({
    ...row,
    id: String(row.session.id),
    visitedAt: toLocal(row.session.scheduledAt),
    state: row.invoice?.invoice.excludedFromCollection ? EXCLUDED : row.state,
  }));
  const atMachine = (pending.data?.pendingMachinePayments ?? []).filter(isFound);
  const isAtMachine = params.get("view") === AT_MACHINE;
  const view = VIEWS.find(({ label }) => label === params.get("view")) ?? VIEWS[0];
  const rows = all.filter((row) => view.states.includes(row.state));
  const selected = isAtMachine ? undefined : rows.find((row) => row.id === params.get("selected"));
  const waiting = isAtMachine
    ? atMachine.find((row) => String(row.invoice.invoice.id) === params.get("selected"))
    : undefined;
  // 精算機の一覧には受診が付かないので、選んだ患者の請求から探す
  const patientId = waiting?.patient.id ?? 0;
  const waitingSession = useData(
    INVOICE_SESSIONS,
    { patientId },
    { enabled: patientId !== 0 },
  ).data?.patientInvoices.find(({ invoice }) => invoice.invoice.id === waiting?.invoice.invoice.id)?.session;

  const patient = selected?.patient ?? waiting?.patient;
  const session = selected?.session ?? waitingSession;
  const invoice = selected?.invoice ?? waiting?.invoice;
  const visit = session && `${formatShortDate(toLocal(session.scheduledAt).slice(0, 10))} の外来`;

  function show(name: string, value: string) {
    setParam("selected", null);
    setParam(name, value);
  }

  /** 一度に見られるのは 31 日まで。はみ出したら、もう一方の日をずらす */
  function showPeriod(name: "from" | "to", value: string) {
    show(name, value);
    const farthest = addDays(value, name === "from" ? MAX_DAYS - 1 : 1 - MAX_DAYS);
    if (name === "from" && (to < value || to > farthest)) setParam("to", farthest);
    if (name === "to" && (from > value || from < farthest)) setParam("from", farthest);
  }

  return (
    <ListLayout
      title="会計"
      panelLabel="選んだ請求"
      menu={
        <>
          <BillingMenu current="請求書と領収" />
          {VIEWS.map(({ label, states }) => (
            <ListMenuItem
              key={label}
              label={label}
              count={query.data && all.filter((row) => states.includes(row.state)).length}
              selected={!isAtMachine && view.label === label}
              onSelect={() => show("view", label)}
            />
          ))}
          <ListMenuItem
            label={AT_MACHINE}
            count={pending.data && atMachine.length}
            selected={isAtMachine}
            onSelect={() => show("view", AT_MACHINE)}
          />
        </>
      }
      filters={
        <>
          {scopeFilter}
          <Input
            type="search"
            aria-label="患者を探す"
            placeholder="患者番号、氏名"
            className="bg-background"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          {(
            [
              ["from", "この受診日から", from],
              ["to", "この受診日まで", to],
            ] as const
          ).map(([name, label, value]) => (
            <Input
              key={name}
              type="date"
              aria-label={label}
              className="bg-background"
              value={value}
              onChange={(event) => event.target.value && showPeriod(name, event.target.value)}
            />
          ))}
        </>
      }
      panel={
        patient ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patient.name}</h2>
              <p className="text-xs text-muted-foreground">
                {patient.patientNumber}　{visit}
              </p>
              {invoice && (
                <p className="mt-2 text-right text-xl font-bold">
                  {formatYen(Number(waiting?.sentAmount ?? invoice.amount))}
                </p>
              )}
            </div>
            <ActionGroup>
              {invoice && (
                <ActionItem
                  onClick={() =>
                    setPaying({ invoiceId: invoice.invoice.id, label: visit ?? "外来", sessionId: session?.id })
                  }
                >
                  請求と領収
                </ActionItem>
              )}
              {session && (
                <ActionItem onClick={() => router.push(`/billing/outpatient/${session.id}`)}>会計を開く</ActionItem>
              )}
              <ActionItem onClick={() => router.push(`/patients/${patient.id}/billing`)}>患者の会計を開く</ActionItem>
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から請求を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle
        title={isAtMachine ? "精算機に送った請求" : `外来の請求　${formatPeriod(from, to)}`}
        note={isAtMachine ? `${atMachine.length}件` : query.data && `${view.label}　${rows.length}件`}
      >
        {!isAtMachine && (
          <Button variant="secondary" onClick={() => setIsExporting(true)}>
            未収と過入を CSV に出力
          </Button>
        )}
      </ScreenTitle>
      {isAtMachine ? (
        <Loaded query={pending}>
          {() => (
            <MachinePayments
              rows={atMachine}
              selectedId={params.get("selected") ?? undefined}
              onSelect={(id) => setParam("selected", id)}
            />
          )}
        </Loaded>
      ) : (
        <Loaded query={query}>
          {() => (
            <DataTable
              rows={rows}
              title={(row) => row.patient.name}
              titleHeader="患者"
              detail={(row) => row.patient.patientNumber}
              selectedId={selected?.id}
              onSelect={(id) => setParam("selected", id)}
              empty="この期間に、当てはまる会計はありません。"
              columns={[
                { header: "受診", width: "w-36", cell: (row) => formatDateTime(row.visitedAt) },
                ...(view.label === UNFINISHED
                  ? [
                      {
                        header: "状態",
                        width: "w-56",
                        cell: (row: (typeof rows)[number]) => (
                          <span className="flex gap-1.5">
                            <Badge variant={row.state === "要再確定" ? "problem" : "pending"}>
                              {row.accounting === null ? "まだ開いていない" : row.state}
                            </Badge>
                            {row.redProblems > 0 && <Badge variant="problem">赤い問題 {row.redProblems}件</Badge>}
                          </span>
                        ),
                      },
                    ]
                  : invoiceColumns<(typeof rows)[number]>().slice(1)),
              ]}
            />
          )}
        </Loaded>
      )}
      {paying && <PaymentDialog {...paying} onClose={() => setPaying(null)} />}
      {isExporting && <ExportDialog scope="外来" today={today} onClose={() => setIsExporting(false)} />}
    </ListLayout>
  );
}

function MachinePayments({
  rows,
  selectedId,
  onSelect,
}: {
  rows: PendingMachinePaymentsQuery["pendingMachinePayments"];
  selectedId: string | undefined;
  onSelect: (id: string) => void;
}) {
  return (
    <DataTable
      rows={rows.map((row) => ({ ...row, id: String(row.invoice.invoice.id) }))}
      title={(row) => row.patient.name}
      titleHeader="患者"
      detail={(row) => row.patient.patientNumber}
      selectedId={selectedId}
      onSelect={onSelect}
      empty="精算機に送ったまま残っている請求はありません。"
      columns={[
        { header: "送った日時", width: "w-40", cell: (row) => formatDateTime(toLocal(row.sentAt)) },
        { header: "送った額", width: "w-28", align: "right", cell: (row) => formatYen(Number(row.sentAmount)) },
        {
          header: "状態",
          width: "w-52",
          cell: (row) =>
            row.paidAmount === null ? (
              <Badge variant="pending">支払いを待っています</Badge>
            ) : (
              <Badge variant="info">支払い済み。領収にしてください</Badge>
            ),
        },
      ]}
    />
  );
}

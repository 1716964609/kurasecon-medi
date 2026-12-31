"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { BatchDialog } from "@/features/billing/batch-dialog";
import { BillingMenu } from "@/features/billing/billing-menu";
import { InpatientInvoicePrint } from "@/features/billing/documents";
import { PaymentDialog } from "@/features/billing/payment-dialog";
import { graphql } from "@/gql";
import type { InpatientBillingsQuery, InpatientDocumentFragment } from "@/gql/graphql";
import { addDays, addMonths, formatMonth, formatPeriod, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { useUrlFilters } from "@/lib/use-url-filters";
import { EstimateDialog } from "./estimate-dialog";
import { CANCEL_INVOICE, CONFIRM_INVOICES, CREATE_INVOICE, DRAFT, PRINT_INVOICES } from "./invoice";

const BILLINGS = graphql(`
  query InpatientBillings($yearMonth: String!) {
    inpatientBillings(yearMonth: $yearMonth) {
      state
      redProblems
      calendar {
        id
        isLocked
      }
      hospitalization {
        id
        admittedOn
        dischargedOn
        status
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

/** 毎日 3 時の取り込みで、失敗した患者（UC-064 の A1） */
const FAILED_SYNCS = graphql(`
  query FailedCostSyncs($date: Date!) {
    inpatientCostSyncs(date: $date, status: "失敗") {
      patient {
        id
        name
      }
    }
  }
`);

const START_BATCH = graphql(`
  mutation StartInvoiceBatch($calendarIds: [Long!]!) {
    startInpatientInvoiceBatch(costCalendarIds: $calendarIds) {
      batch {
        id
      }
    }
  }
`);

const STATES = ["退院請求の対象", "定期請求の対象", "作成済み", "作成後に変更あり", "未作成"] as const;
type Billing = InpatientBillingsQuery["inpatientBillings"][number];

/** S19 入院計算（UC-066） */
export function InpatientScreen() {
  const now = useNow();
  return now && <Billings today={now.slice(0, 10)} />;
}

function Billings({ today }: { today: string }) {
  const act = useAction();
  const router = useRouter();
  const { isSending, reasons, submit, clear } = useSubmit();
  const { params, setParam } = useUrlFilters();
  // 氏名は個人情報なので URL に入れない（NFR-030）
  const [keyword, setKeyword] = useState("");
  const [checked, setChecked] = useState<string[]>([]);
  const [batchId, setBatchId] = useState<number | null>(null);
  const [documents, setDocuments] = useState<InpatientDocumentFragment[] | null>(null);
  const [dialog, setDialog] = useState<"請求と領収" | "概算" | null>(null);

  // 請求するのは、ふつう終わった月の分
  const month = params.get("month") ?? addMonths(`${today.slice(0, 7)}-01`, -1).slice(0, 7);
  const query = useData(BILLINGS, { yearMonth: month }, { pollSeconds: 30 });
  const failed = useData(FAILED_SYNCS, { date: addDays(today, -1) }).data?.inpatientCostSyncs ?? [];
  const candidates = (query.data?.inpatientBillings ?? [])
    .filter(({ patient }) => matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana))
    .map((billing) => ({ ...billing, id: String(billing.calendar.id) }));
  // 初めは、件数のある最初の状態を開く
  const view =
    STATES.find((state) => state === params.get("view")) ??
    STATES.find((state) => candidates.some((row) => row.state === state)) ??
    STATES[0];
  const rows = candidates.filter((row) => row.state === view);
  const selected = candidates.find((row) => row.id === params.get("selected"));
  const targets = rows.filter((row) => checked.includes(row.id));
  const isDraft = ({ invoice }: Billing) => invoice?.invoice.status === DRAFT;
  const idsOf = (billings: Billing[]) => billings.flatMap(({ invoice }) => (invoice ? [invoice.invoice.id] : []));

  function show(name: string, value: string) {
    setChecked([]);
    clear();
    setParam(name, value);
  }

  const run = (action: () => Promise<unknown>) =>
    submit(async () => {
      await action();
      setChecked([]);
    });
  const createAll = (billings: Billing[]) =>
    run(async () => {
      const { startInpatientInvoiceBatch } = await act(START_BATCH, {
        calendarIds: billings.map(({ calendar }) => calendar.id),
      });
      setBatchId(startInpatientInvoiceBatch.batch.id);
    });
  const print = (billings: Billing[]) =>
    run(async () => {
      const { printInpatientInvoices } = await act(PRINT_INVOICES, { ids: idsOf(billings) });
      setDocuments(printInpatientInvoices.documents);
    });
  // 費用が変わった請求は、取り消してから作り直す（A1）
  const recreate = (billings: Billing[]) =>
    run(async () => {
      for (const id of idsOf(billings)) await act(CANCEL_INVOICE, { id });
      for (const { calendar } of billings) await act(CREATE_INVOICE, { calendarId: calendar.id });
    });

  return (
    <ListLayout
      title="会計"
      panelLabel="選んだ患者"
      menu={
        <>
          <BillingMenu current="入院計算" />
          {STATES.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={query.data && candidates.filter((row) => row.state === label).length}
              selected={view === label}
              onSelect={() => show("view", label)}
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
          <Input
            type="month"
            aria-label="診療月"
            className="bg-background"
            value={month}
            onChange={(event) => event.target.value && show("month", event.target.value)}
          />
        </>
      }
      panel={
        selected ? (
          <SelectedBilling
            row={selected}
            isSending={isSending}
            onOpen={() => router.push(`/billing/inpatient/${selected.hospitalization.id}/${month}`)}
            onPay={() => setDialog("請求と領収")}
            onEstimate={() => setDialog("概算")}
            onConfirm={() => run(() => act(CONFIRM_INVOICES, { ids: idsOf([selected]) }))}
            onPrint={() => print([selected])}
            onCancel={() => run(() => act(CANCEL_INVOICE, { id: idsOf([selected])[0] }))}
            onOpenPatient={() => router.push(`/patients/${selected.patient.id}/billing`)}
          />
        ) : (
          <p className="px-1 text-muted-foreground">一覧から患者を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={`${formatMonth(month)}の入院計算`} note={query.data && `${view}　${rows.length}件`}>
        {view === "作成済み" ? (
          <>
            <Button
              variant="secondary"
              disabled={targets.length === 0 || targets.some((row) => !isDraft(row)) || isSending}
              onClick={() => run(() => act(CONFIRM_INVOICES, { ids: idsOf(targets) }))}
            >
              金額を確かめて確定
            </Button>
            <Button
              disabled={targets.length === 0 || targets.some(isDraft) || isSending}
              title={targets.some(isDraft) ? "先に確定してください" : undefined}
              onClick={() => print(targets)}
            >
              請求書を印刷
            </Button>
          </>
        ) : view === "作成後に変更あり" ? (
          <Button disabled={targets.length === 0 || isSending} onClick={() => recreate(targets)}>
            取り消して作り直す
          </Button>
        ) : (
          view !== "未作成" && (
            <Button disabled={targets.length === 0 || isSending} onClick={() => createAll(targets)}>
              まとめて請求を作る
            </Button>
          )
        )}
      </ScreenTitle>
      <div className="mb-4 flex flex-col gap-2.5 empty:hidden">
        <Refusal reasons={reasons} />
        {failed.length > 0 && (
          <Notice tone="problem" title="今朝の取り込みに失敗した患者がいます">
            {failed.map(({ patient }) => patient.name).join("、")}
            。コストカレンダーで、費用を取り込み直してください。
          </Notice>
        )}
      </div>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={(row) => row.patient.name}
            titleHeader="患者"
            detail={(row) => row.patient.patientNumber}
            selectedId={selected?.id}
            onSelect={(id) => setParam("selected", id)}
            checked={view === "未作成" ? undefined : checked}
            onCheck={setChecked}
            empty={`${view}のものはありません。`}
            columns={[
              {
                header: "入院と退院",
                width: "w-40",
                cell: ({ hospitalization }) => formatPeriod(hospitalization.admittedOn, hospitalization.dischargedOn),
              },
              {
                header: "請求額",
                width: "w-26",
                align: "right",
                cell: ({ invoice }) => (invoice ? formatYen(Number(invoice.amount)) : "―"),
              },
              {
                header: "状態",
                width: "w-44",
                cell: ({ invoice, redProblems, calendar }) => (
                  <span className="flex flex-wrap gap-1">
                    {invoice && (
                      <Badge variant={invoice.invoice.status === "確定済" ? "done" : "pending"}>
                        {invoice.invoice.status}
                      </Badge>
                    )}
                    {redProblems > 0 && <Badge variant="problem">確定不可 {redProblems}</Badge>}
                    {calendar.isLocked && <Badge variant="outline">ロック中</Badge>}
                  </span>
                ),
              },
            ]}
          />
        )}
      </Loaded>
      {batchId !== null && (
        <BatchDialog batchId={batchId} title="まとめて請求を作る" onClose={() => setBatchId(null)} />
      )}
      {documents && <InpatientInvoicePrint documents={documents} onClose={() => setDocuments(null)} />}
      {dialog === "請求と領収" && selected?.invoice && (
        <PaymentDialog
          invoiceId={selected.invoice.invoice.id}
          label={`${formatMonth(month)}分の入院`}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === "概算" && selected && (
        <EstimateDialog
          hospitalizationId={selected.hospitalization.id}
          patientName={selected.patient.name}
          through={selected.hospitalization.dischargedOn ?? today}
          onClose={() => setDialog(null)}
        />
      )}
    </ListLayout>
  );
}

function SelectedBilling({
  row: { patient, hospitalization, invoice },
  isSending,
  onOpen,
  onPay,
  onEstimate,
  onConfirm,
  onPrint,
  onCancel,
  onOpenPatient,
}: {
  row: Billing;
  isSending: boolean;
} & Record<"onOpen" | "onPay" | "onEstimate" | "onConfirm" | "onPrint" | "onCancel" | "onOpenPatient", () => void>) {
  const status = invoice?.invoice.status;
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　入院 {hospitalization.admittedOn && formatShortDate(hospitalization.admittedOn)}
        </p>
        {invoice && <p className="mt-2 text-right text-xl font-bold">{formatYen(Number(invoice.amount))}</p>}
      </div>
      <ActionGroup>
        <ActionItem onClick={onOpen}>コストカレンダーを開く</ActionItem>
        <ActionItem onClick={onEstimate}>退院日までの概算</ActionItem>
      </ActionGroup>
      {invoice && (
        <ActionGroup>
          {status === DRAFT && (
            <ActionItem disabled={isSending} onClick={onConfirm}>
              金額を確かめて確定
            </ActionItem>
          )}
          {status === "確定済" && (
            <ActionItem disabled={isSending} onClick={onPrint}>
              請求書を印刷
            </ActionItem>
          )}
          <ActionItem onClick={onPay}>請求と領収</ActionItem>
          <ActionItem disabled={isSending || Number(invoice.paidAmount) !== 0} onClick={onCancel}>
            請求を取り消す
          </ActionItem>
        </ActionGroup>
      )}
      <ActionGroup>
        <ActionItem onClick={onOpenPatient}>患者の会計を開く</ActionItem>
      </ActionGroup>
    </>
  );
}

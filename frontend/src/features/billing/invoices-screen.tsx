"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import { addMonths, formatMonth } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { useUrlFilters } from "@/lib/use-url-filters";
import { BatchDialog } from "./batch-dialog";
import { BillingMenu } from "./billing-menu";
import { ExportDialog, type Scope } from "./export-dialog";
import { invoiceColumns } from "./invoice-columns";
import { OutpatientInvoices } from "./outpatient-invoices";
import { PaymentDialog, type Paying } from "./payment-dialog";
import { usePaymentMethods } from "./payment-methods";

const COLLECTIONS = graphql(`
  query InpatientCollections($yearMonth: String!) {
    inpatientCollections(yearMonth: $yearMonth) {
      state
      calendar {
        id
        hospitalizationId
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

const START_BATCH = graphql(`
  mutation StartPaymentBatch($invoiceIds: [Long!]!, $paymentMethodId: Long) {
    startInpatientPaymentBatch(invoiceIds: $invoiceIds, paymentMethodId: $paymentMethodId) {
      batch {
        id
      }
    }
  }
`);

const EXCLUDED = "回収対象外";
const VIEWS = [
  { label: "未収あり", state: "未収" },
  { label: "過入あり", state: "過入" },
  { label: "満額領収済み", state: "全額領収" },
  { label: EXCLUDED, state: EXCLUDED },
] as const;

const SCOPES: Scope[] = ["入院", "外来"];

/** S21 請求書と領収（UC-061、UC-067）。入院は診療月、外来は受診日の期間で見る */
export function InvoicesScreen() {
  const now = useNow();
  const router = useRouter();
  const { params } = useUrlFilters();
  if (!now) return null;
  const today = now.slice(0, 10);
  const scope = params.get("scope") === "外来" ? "外来" : "入院";
  const scopeFilter = (
    <Chips
      label="入院と外来"
      options={SCOPES}
      value={scope}
      // 表示の種類も期間も違うので、ほかの条件は引き継がない
      onChange={(next) => router.replace(next === "外来" ? "?scope=外来" : "/billing/invoices")}
    />
  );
  return scope === "外来" ? (
    <OutpatientInvoices today={today} scopeFilter={scopeFilter} />
  ) : (
    <InpatientInvoices today={today} scopeFilter={scopeFilter} />
  );
}

function InpatientInvoices({ today, scopeFilter }: { today: string; scopeFilter: React.ReactNode }) {
  const router = useRouter();
  const act = useAction();
  const { params, setParam } = useUrlFilters();
  const methods = usePaymentMethods();
  const [keyword, setKeyword] = useState("");
  const [checked, setChecked] = useState<string[]>([]);
  const [dialog, setDialog] = useState<"まとめて領収" | "出力" | null>(null);
  // 領収すると一覧の行が移るので、選んだ行とは別に持つ
  const [paying, setPaying] = useState<Paying | null>(null);
  const [batchId, setBatchId] = useState<number | null>(null);
  const close = () => setDialog(null);

  const month = params.get("month") ?? addMonths(`${today.slice(0, 7)}-01`, -1).slice(0, 7);
  const query = useData(COLLECTIONS, { yearMonth: month }, { pollSeconds: 30 });
  const all = (query.data?.inpatientCollections ?? [])
    .filter(({ patient }) => matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana))
    .map((row) => ({
      ...row,
      id: String(row.invoice.invoice.id),
      state: row.invoice.invoice.excludedFromCollection ? EXCLUDED : row.state,
    }));
  const view = VIEWS.find(({ label }) => label === params.get("view")) ?? VIEWS[0];
  const rows = all.filter((row) => row.state === view.state);
  const selected = rows.find((row) => row.id === params.get("selected"));
  const targets = rows.filter((row) => checked.includes(row.id));
  const total = targets.reduce((sum, { invoice }) => sum + Number(invoice.balance), 0);

  function show(name: string, value: string) {
    setChecked([]);
    setParam("selected", null);
    setParam(name, value);
  }

  return (
    <ListLayout
      title="会計"
      panelLabel="選んだ請求"
      menu={
        <>
          <BillingMenu current="請求書と領収" />
          {VIEWS.map(({ label, state }) => (
            <ListMenuItem
              key={label}
              label={label}
              count={query.data && all.filter((row) => row.state === state).length}
              selected={view.label === label}
              onSelect={() => show("view", label)}
            />
          ))}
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
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{selected.patient.name}</h2>
              <p className="text-xs text-muted-foreground">
                {selected.patient.patientNumber}　{formatMonth(month)}分の入院
              </p>
              <p className="mt-2 text-right text-xl font-bold">{formatYen(Number(selected.invoice.amount))}</p>
            </div>
            <ActionGroup>
              <ActionItem
                onClick={() =>
                  setPaying({ invoiceId: selected.invoice.invoice.id, label: `${formatMonth(month)}分の入院` })
                }
              >
                請求と領収
              </ActionItem>
              <ActionItem
                onClick={() => router.push(`/billing/inpatient/${selected.calendar.hospitalizationId}/${month}`)}
              >
                コストカレンダーを開く
              </ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patient.id}/billing`)}>
                患者の会計を開く
              </ActionItem>
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から請求を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={`${formatMonth(month)}の入院の請求`} note={query.data && `${view.label}　${rows.length}件`}>
        <Button variant="secondary" onClick={() => setDialog("出力")}>
          未収と過入を CSV に出力
        </Button>
        {view.state === "未収" && (
          <Button disabled={targets.length === 0} onClick={() => setDialog("まとめて領収")}>
            まとめて領収
          </Button>
        )}
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ patient }) => patient.name}
            titleHeader="患者"
            detail={({ patient }) => patient.patientNumber}
            columns={invoiceColumns()}
            selectedId={selected?.id}
            onSelect={(id) => setParam("selected", id)}
            checked={view.state === "未収" ? checked : undefined}
            onCheck={setChecked}
            empty={`${view.label}の請求はありません。`}
          />
        )}
      </Loaded>

      {paying && <PaymentDialog {...paying} onClose={() => setPaying(null)} />}
      {dialog === "まとめて領収" && (
        <FormDialog
          open
          onOpenChange={close}
          title="まとめて領収"
          description={`${targets.length} 件、合計 ${formatYen(total)} を、すべて全額領収として登録します。`}
          fields={[
            { name: "method", label: "支払方法（選ばなければ、入院の初期値）", type: "select", options: methods },
          ]}
          action="全額領収にする"
          onSave={async ({ method }) => {
            const { startInpatientPaymentBatch } = await act(START_BATCH, {
              invoiceIds: targets.map(({ invoice }) => invoice.invoice.id),
              paymentMethodId: method ? Number(method) : null,
            });
            setChecked([]);
            setBatchId(startInpatientPaymentBatch.batch.id);
            close();
          }}
        />
      )}
      {dialog === "出力" && <ExportDialog scope="入院" today={today} onClose={close} />}
      {batchId !== null && <BatchDialog batchId={batchId} title="まとめて領収" onClose={() => setBatchId(null)} />}
    </ListLayout>
  );
}

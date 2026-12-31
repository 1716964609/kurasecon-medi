"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { Invoice } from "@/fake/types";
import { downloadCsv } from "@/lib/download";
import { formatYen } from "@/lib/money";
import { matchesSearch } from "@/lib/search";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { balanceOf, collectionState, invoiceTotal, paidAmount, type CollectionState } from "./amounts";
import { BillingMenu } from "./billing-menu";
import { INVOICE_COLUMNS } from "./invoice-columns";
import { InvoiceDialog } from "./invoice-dialog";
import { useBilling } from "./use-billing";

const VIEWS: { label: string; state: CollectionState }[] = [
  { label: "未収あり", state: "未収" },
  { label: "過入あり", state: "過入" },
  { label: "満額領収済み", state: "領収済" },
  { label: "回収対象外", state: "回収しない" },
];

/** S21 請求書と領収（UC-061、UC-067） */
export function InvoicesScreen() {
  const { data } = useFakeStore();
  const { payInFull } = useBilling();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [checked, setChecked] = useState<string[]>([]);
  const [openInvoiceId, setOpenInvoiceId] = useState<string | null>(null);
  const [isPayingInFull, setIsPayingInFull] = useState(false);

  const view = VIEWS.find((v) => v.label === params.get("view")) ?? VIEWS[0];
  const scope = params.get("scope") ?? ALL;
  const patientOf = (invoice: Invoice) => data.patients.find((p) => p.id === invoice.patientId)!;

  const candidates = data.invoices
    .filter((invoice) => scope === ALL || invoice.scope === scope)
    .filter((invoice) => {
      const patient = patientOf(invoice);
      return matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana);
    })
    .sort((a, b) => b.billedOn.localeCompare(a.billedOn));
  const rows = candidates.filter((invoice) => collectionState(invoice) === view.state);
  const selected = rows.find((invoice) => invoice.id === params.get("selected"));
  const selectedCalendar = data.costCalendars.find((c) => c.id === selected?.costCalendarId);
  const target = rows.filter((invoice) => checked.includes(invoice.id));
  const total = target.reduce((sum, invoice) => sum + balanceOf(invoice), 0);

  function exportCsv() {
    downloadCsv(`${view.label}.csv`, [
      ["患者番号", "氏名", "入外", "請求", "請求日", "請求額", "領収額", "残り"],
      ...rows.map((invoice) => [
        patientOf(invoice).patientNumber,
        patientOf(invoice).name,
        invoice.scope,
        invoice.label,
        invoice.billedOn,
        invoiceTotal(invoice),
        paidAmount(invoice),
        balanceOf(invoice),
      ]),
    ]);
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
              count={candidates.filter((invoice) => collectionState(invoice) === state).length}
              selected={view.label === label}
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
          <FilterSelect
            label="入外"
            value={scope}
            options={["外来", "入院"]}
            onChange={(value) => setParam("scope", value)}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patientOf(selected).name}</h2>
              <p className="text-xs text-muted-foreground">
                {patientOf(selected).patientNumber}　{selected.scope}　{selected.label}
              </p>
              <p className="mt-2 text-right text-xl font-bold">{formatYen(invoiceTotal(selected))}</p>
            </div>
            <ActionGroup>
              <ActionItem onClick={() => setOpenInvoiceId(selected.id)}>請求と領収</ActionItem>
              {selected.sessionId && (
                <ActionItem onClick={() => router.push(`/billing/outpatient/${selected.sessionId}`)}>
                  外来会計を開く
                </ActionItem>
              )}
              {selectedCalendar && (
                <ActionItem
                  onClick={() =>
                    router.push(`/billing/inpatient/${selectedCalendar.hospitalizationId}/${selectedCalendar.month}`)
                  }
                >
                  コストカレンダーを開く
                </ActionItem>
              )}
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/billing`)}>
                患者の会計を開く
              </ActionItem>
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から請求を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={view.label} note={`${rows.length}件`}>
        <Button variant="secondary" disabled={rows.length === 0} onClick={exportCsv}>
          CSV に出力
        </Button>
        {view.state === "未収" && (
          <Button disabled={target.length === 0} onClick={() => setIsPayingInFull(true)}>
            まとめて領収
          </Button>
        )}
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(invoice) => patientOf(invoice).name}
        titleHeader="患者"
        detail={(invoice) => `${patientOf(invoice).patientNumber}　${invoice.scope}　${invoice.label}`}
        columns={INVOICE_COLUMNS}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        checked={view.state === "未収" ? checked : undefined}
        onCheck={setChecked}
        empty={`${view.label}の請求はありません。`}
      />

      <InvoiceDialog invoiceId={openInvoiceId} onClose={() => setOpenInvoiceId(null)} />
      <FormDialog
        open={isPayingInFull}
        onOpenChange={setIsPayingInFull}
        title="まとめて領収"
        description={`${target.length} 件、合計 ${formatYen(total)} を、すべて全額領収として登録します。`}
        fields={[{ name: "method", label: "支払方法", type: "select", options: data.paymentMethods, required: true }]}
        initial={{ method: data.paymentMethods[2] }}
        action="全額領収にする"
        onSave={({ method }) => {
          payInFull(checked, method);
          setChecked([]);
          setIsPayingInFull(false);
        }}
      />
    </ListLayout>
  );
}

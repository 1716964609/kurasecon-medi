"use client";

import Link from "next/link";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import type { Patient, Settlement } from "@/fake/types";
import { calculateTotals, invoiceState } from "@/fake/screens/inpatient-billing/totals";
import { formatDateTime, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { balanceOf, invoiceTotal } from "./amounts";
import { pointsOfShares, sharesOf } from "./insurance-burden";
import { ConsentDialog } from "./consent-dialog";
import { INVOICE_COLUMNS } from "./invoice-columns";
import { InvoiceDialog } from "./invoice-dialog";
import { InvoicePrintDialog } from "./invoice-prints";
import { useBilling } from "./use-billing";

const ACCOUNTING_VARIANT = { 未確定: "pending", 確定: "done", 要再確定: "problem" } as const;

/** S10 患者の会計（UC-057、UC-061、UC-062） */
export const PatientBillingScreen = withPatient(function PatientBilling({ patient }: { patient: Patient }) {
  const { data } = useFakeStore();
  const billing = useBilling();
  const [openInvoiceId, setOpenInvoiceId] = useState<string | null>(null);
  const [dialog, setDialog] = useState<"一括精算" | "同意" | null>(null);
  const [printing, setPrinting] = useState<Settlement | null>(null);
  const [cancelling, setCancelling] = useState<Settlement | null>(null);

  const today = data.now.slice(0, 10);
  const invoices = data.invoices
    .filter((i) => i.patientId === patient.id)
    .sort((a, b) => b.billedOn.localeCompare(a.billedOn));
  const accountings = data.accountings
    .map((a) => ({ ...a, session: data.sessions.find((s) => s.id === a.sessionId) }))
    .filter((a) => a.session?.patientId === patient.id)
    .sort((a, b) => b.session!.scheduledAt.localeCompare(a.session!.scheduledAt));
  const stayIds = data.hospitalizations.filter((h) => h.patientId === patient.id).map((h) => h.id);
  const calendars = data.costCalendars
    .filter((c) => stayIds.includes(c.hospitalizationId))
    .sort((a, b) => b.month.localeCompare(a.month));
  const settlements = data.settlements.filter((s) => s.patientId === patient.id);
  const consents = data.consents.filter((c) => c.patientId === patient.id);

  /** 期間の中の、全額未収の外来の請求（BR-171） */
  const unpaidBetween = (from: string, to: string) =>
    invoices.filter(
      (i) =>
        i.scope === "外来" &&
        !i.isClosed &&
        i.payments.length === 0 &&
        invoiceTotal(i) > 0 &&
        i.billedOn >= from &&
        i.billedOn <= to,
    );

  return (
    <PatientLayout patient={patient} currentTab="会計">
      <Section
        title="請求と領収"
        actions={
          <Button variant="secondary" size="sm" onClick={() => setDialog("一括精算")}>
            まとめて精算
          </Button>
        }
      >
        <DataTable
          rows={invoices}
          title={(invoice) => invoice.label}
          titleHeader="請求"
          detail={(invoice) => [invoice.scope, invoice.settlementId && "一括精算"].filter(Boolean).join("　")}
          columns={INVOICE_COLUMNS}
          onSelect={setOpenInvoiceId}
          empty="請求はまだありません。"
        />
      </Section>

      {settlements.length > 0 && (
        <Section title="一括精算">
          <DataTable
            rows={settlements}
            title={(s) => `${formatShortDate(s.startDate)}～${formatShortDate(s.endDate)}`}
            titleHeader="期間"
            columns={[
              { header: "精算した日時", width: "w-44", cell: (s) => formatDateTime(s.settledAt) },
              { header: "合計", width: "w-28", align: "right", cell: (s) => formatYen(s.total) },
              {
                header: "操作",
                width: "w-48",
                cell: (s) => (
                  <span className="flex gap-1.5">
                    <Button variant="secondary" size="xs" onClick={() => setPrinting(s)}>
                      領収書を印刷
                    </Button>
                    <Button variant="ghost" size="xs" onClick={() => setCancelling(s)}>
                      取り消す
                    </Button>
                  </span>
                ),
              },
            ]}
          />
        </Section>
      )}

      <Section title="外来会計">
        <DataTable
          rows={accountings}
          title={(a) => formatShortDate(a.session!.scheduledAt)}
          titleHeader="診療日"
          detail={(a) => `${a.session!.visitPurpose}　医師 ${a.session!.doctor}`}
          columns={[
            {
              header: "合計点数",
              width: "w-28",
              align: "right",
              cell: (a) => {
                const on = a.session!.scheduledAt.slice(0, 10);
                return `${formatNumber(pointsOfShares(sharesOf(data, patient, a.units, on)))}点`;
              },
            },
            {
              header: "状態",
              width: "w-28",
              cell: (a) => <Badge variant={ACCOUNTING_VARIANT[a.status]}>{a.status}</Badge>,
            },
            {
              header: "操作",
              width: "w-24",
              cell: (a) => (
                <Link
                  href={`/billing/outpatient/${a.sessionId}`}
                  className={buttonVariants({ variant: "secondary", size: "xs" })}
                >
                  開く
                </Link>
              ),
            },
          ]}
          empty="外来会計はまだありません。"
        />
      </Section>

      {calendars.length > 0 && (
        <Section title="コストカレンダー">
          <DataTable
            rows={calendars}
            title={(c) => formatMonth(c.month)}
            titleHeader="診療月"
            columns={[
              {
                header: "合計点数",
                width: "w-28",
                align: "right",
                cell: (c) => `${formatNumber(calculateTotals(data, c, patient).points)}点`,
              },
              {
                header: "状態",
                width: "w-40",
                cell: (c) =>
                  invoiceState(
                    data,
                    c,
                    invoices.find((i) => i.costCalendarId === c.id),
                  ),
              },
              {
                header: "操作",
                width: "w-24",
                cell: (c) => (
                  <Link
                    href={`/billing/inpatient/${c.hospitalizationId}/${c.month}`}
                    className={buttonVariants({ variant: "secondary", size: "xs" })}
                  >
                    開く
                  </Link>
                ),
              },
            ]}
          />
        </Section>
      )}

      <Section
        title="保険外費用の同意"
        actions={
          <Button variant="secondary" size="sm" onClick={() => setDialog("同意")}>
            同意を登録
          </Button>
        }
      >
        <DataTable
          rows={consents}
          title={(c) => c.serviceName}
          titleHeader="費用"
          columns={[
            { header: "金額", width: "w-28", align: "right", cell: (c) => formatYen(c.amount) },
            { header: "説明した人", width: "w-32", cell: (c) => c.explainedBy },
            { header: "同意日", width: "w-28", cell: (c) => formatShortDate(c.agreedOn) },
            {
              header: "状態",
              width: "w-28",
              cell: (c) =>
                c.revokedOn ? <Badge variant="outline">無効</Badge> : <Badge variant="done">同意済み</Badge>,
            },
          ]}
          empty="同意の記録はまだありません。"
        />
      </Section>

      <InvoiceDialog invoiceId={openInvoiceId} onClose={() => setOpenInvoiceId(null)} />
      <ConsentDialog
        patientId={patient.id}
        open={dialog === "同意"}
        onOpenChange={(open) => !open && setDialog(null)}
      />
      <FormDialog
        open={dialog === "一括精算"}
        onOpenChange={(open) => !open && setDialog(null)}
        title="まとめて精算"
        description="期間の中の、まだ一度も領収していない外来の請求を、すべて領収済みにします。"
        fields={[
          { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
          { name: "endDate", label: "終了日", type: "date", required: true, width: "half" },
          { name: "method", label: "支払方法", type: "select", options: data.paymentMethods, required: true },
        ]}
        initial={{ startDate: `${today.slice(0, 4)}-01-01`, endDate: today, method: data.paymentMethods[0] }}
        validate={({ startDate, endDate }) => ({
          endDate:
            unpaidBetween(startDate, endDate).length === 0
              ? "この期間に、まとめて精算できる請求はありません。"
              : undefined,
        })}
        note={({ startDate, endDate }) => {
          const targets = unpaidBetween(startDate ?? "", endDate ?? "");
          return (
            targets.length > 0 && (
              <div className="rounded-lg bg-muted px-4 py-1">
                <ul className="divide-y">
                  {targets.map((i) => (
                    <li key={i.id} className="flex justify-between py-2">
                      {i.label}
                      <span>{formatYen(balanceOf(i))}</span>
                    </li>
                  ))}
                </ul>
                <p className="flex justify-between border-t py-2 font-bold">
                  合計
                  <span>{formatYen(targets.reduce((sum, i) => sum + balanceOf(i), 0))}</span>
                </p>
              </div>
            )
          );
        }}
        action="精算する"
        onSave={({ startDate, endDate, method }) => {
          billing.settle(patient.id, unpaidBetween(startDate, endDate), { startDate, endDate }, method);
          setDialog(null);
        }}
      />
      <ConfirmDialog
        open={cancelling !== null}
        onOpenChange={(open) => !open && setCancelling(null)}
        title="一括精算を取り消しますか"
        description="まとめて領収した請求を、すべて未収に戻します。"
        action="取り消す"
        onConfirm={() => cancelling && billing.cancelSettlement(cancelling.id)}
      />
      <InvoicePrintDialog
        kind={printing && "領収書"}
        invoices={invoices.filter((i) => printing && i.settlementId === printing.id)}
        onClose={() => setPrinting(null)}
      />
    </PatientLayout>
  );
});

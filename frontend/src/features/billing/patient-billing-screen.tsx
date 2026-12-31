"use client";

import Link from "next/link";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { MoreButton } from "@/components/more-button";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { graphql } from "@/gql";
import { formatMonth, formatPeriod, formatShortDate, toLocal } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useVisitPurposes } from "@/lib/masters";
import { useData, useDataList, usePages } from "@/lib/query";
import { ConsentsSection } from "./consents-section";
import { invoiceColumns } from "./invoice-columns";
import { PaymentDialog, type Paying } from "./payment-dialog";
import { SettlementsSection } from "./settlements-section";

const VISITS = graphql(`
  query BillingVisits($patientId: Long!, $after: SessionPositionInput) {
    patientAccountings(patientId: $patientId, after: $after) {
      hasMore
      accountings {
        session {
          id
          scheduledAt
          status
          visitPurposeId
        }
        totalPoints
        accounting {
          status
        }
        invoice {
          ...InvoiceFields
        }
      }
    }
  }
`);

const STAYS = graphql(`
  query BillingStays($patientId: Long!) {
    hospitalizations(patientId: $patientId) {
      hospitalization {
        id
        admittedOn
        dischargedOn
      }
    }
  }
`);

const STAY_MONTHS = graphql(`
  query StayMonths($hospitalizationId: Long!) {
    costCalendars(hospitalizationId: $hospitalizationId) {
      id
      yearMonth
    }
  }
`);

const INVOICES = graphql(`
  query PatientInvoices($patientId: Long!) {
    patientInvoices(patientId: $patientId) {
      calendar {
        id
      }
      accidentStatement {
        id
        periodStart
        periodEnd
        scope
      }
      invoice {
        ...InvoiceFields
      }
    }
  }
`);

const ACCOUNTING_VARIANT = { 未確定: "pending", 確定: "done", 要再確定: "problem" } as const;

/** S10 患者の会計（UC-057、UC-061、UC-062） */
export const PatientBillingScreen = withPatient(function PatientBilling({ patient, now }) {
  const today = now.slice(0, 10);
  const [paying, setPaying] = useState<Paying | null>(null);

  return (
    <PatientLayout patientId={patient.id} now={now} currentTab="会計">
      <Outpatient patientId={patient.id} today={today} onPay={setPaying} />
      <SettlementsSection patientId={patient.id} today={today} />
      <Inpatient patientId={patient.id} onPay={setPaying} />
      <Accidents patientId={patient.id} onPay={setPaying} />
      <ConsentsSection patientId={patient.id} today={today} />
      {paying && <PaymentDialog {...paying} onClose={() => setPaying(null)} />}
    </PatientLayout>
  );
});

function Outpatient({
  patientId,
  today,
  onPay,
}: {
  patientId: number;
  today: string;
  onPay: (paying: Paying) => void;
}) {
  const purposes = useVisitPurposes(today);
  const query = usePages(VISITS, { patientId }, ({ patientAccountings: { accountings, hasMore } }) => {
    const last = accountings.at(-1)?.session;
    return hasMore && last ? { after: { id: last.id, scheduledAt: last.scheduledAt } } : undefined;
  });
  const rows = (query.data ?? [])
    .flatMap(({ patientAccountings }) => patientAccountings.accountings)
    .map((row) => ({ ...row, id: String(row.session.id) }));

  return (
    <Section title="外来の会計">
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ session }) => formatShortDate(toLocal(session.scheduledAt).slice(0, 10))}
            titleHeader="受診日"
            detail={({ session }) => purposes.find(({ value }) => value === String(session.visitPurposeId))?.label}
            columns={[
              {
                header: "合計点数",
                width: "w-24",
                align: "right",
                cell: ({ totalPoints }) => (totalPoints === null ? "―" : `${formatNumber(totalPoints)}点`),
              },
              {
                header: "状態",
                width: "w-24",
                cell: ({ accounting }) =>
                  accounting && <Badge variant={ACCOUNTING_VARIANT[accounting.status]}>{accounting.status}</Badge>,
              },
              ...invoiceColumns(),
              {
                header: "操作",
                width: "w-44",
                cell: ({ session, invoice }) =>
                  // 会計を開けるのは、診察が終わってから
                  session.status !== "会計待" && session.status !== "会計済" ? (
                    <span className="text-muted-foreground">{session.status}</span>
                  ) : (
                    <Actions
                      href={`/billing/outpatient/${session.id}`}
                      onPay={
                        invoice
                          ? () =>
                              onPay({
                                invoiceId: invoice.invoice.id,
                                label: `${formatShortDate(toLocal(session.scheduledAt).slice(0, 10))} の外来`,
                                sessionId: session.id,
                              })
                          : undefined
                      }
                    />
                  ),
              },
            ]}
            empty="外来の会計はまだありません。"
          />
        )}
      </Loaded>
      <MoreButton query={query} />
    </Section>
  );
}

/** 入院している月ごとの請求 */
function Inpatient({ patientId, onPay }: { patientId: number; onPay: (paying: Paying) => void }) {
  const stays = (useData(STAYS, { patientId }).data?.hospitalizations ?? []).map(
    ({ hospitalization }) => hospitalization,
  );
  const months = useDataList(
    STAY_MONTHS,
    stays.map(({ id }) => ({ hospitalizationId: id })),
  ).data;
  const calendars = stays.flatMap((stay, index) =>
    (months?.[index]?.costCalendars ?? []).map((calendar) => ({ ...calendar, stay })),
  );
  const invoices = useData(INVOICES, { patientId }).data?.patientInvoices;
  if (calendars.length === 0) return null;

  return (
    <Section title="入院の会計">
      <DataTable
        rows={calendars
          .map((calendar) => {
            const invoice = invoices?.find((i) => i.calendar?.id === calendar.id)?.invoice ?? null;
            return { ...calendar, id: String(calendar.id), invoice };
          })
          .sort((a, b) => b.yearMonth.localeCompare(a.yearMonth))}
        title={({ yearMonth }) => formatMonth(yearMonth)}
        titleHeader="診療月"
        detail={({ stay }) => `入院 ${formatPeriod(stay.admittedOn, stay.dischargedOn)}`}
        columns={[
          {
            header: "状態",
            width: "w-36",
            cell: ({ invoice }) => invoices && (invoice?.invoice.status ?? "請求未作成"),
          },
          ...invoiceColumns(),
          {
            header: "操作",
            width: "w-44",
            cell: ({ stay, yearMonth, invoice }) => (
              <Actions
                href={`/billing/inpatient/${stay.id}/${yearMonth}`}
                onPay={
                  invoice
                    ? () => onPay({ invoiceId: invoice.invoice.id, label: `${formatMonth(yearMonth)}分の入院` })
                    : undefined
                }
              />
            ),
          },
        ]}
      />
    </Section>
  );
}

/** 自賠責の明細書から作った請求。患者に渡した明細書の文書料と、自賠責で足りなかった分（UC-085、UC-086） */
function Accidents({ patientId, onPay }: { patientId: number; onPay: (paying: Paying) => void }) {
  const rows = (useData(INVOICES, { patientId }).data?.patientInvoices ?? []).flatMap(
    ({ accidentStatement, invoice }) =>
      accidentStatement ? [{ id: String(invoice.invoice.id), statement: accidentStatement, invoice }] : [],
  );
  if (rows.length === 0) return null;
  return (
    <Section title="交通事故の書類の会計" note="患者に渡した明細書の文書料と、保険会社の入金で足りなかった分">
      <DataTable
        rows={rows}
        title={({ statement }) => formatPeriod(statement.periodStart, statement.periodEnd)}
        titleHeader="明細書の期間"
        detail={({ statement }) => statement.scope}
        columns={[
          ...invoiceColumns(),
          {
            header: "操作",
            width: "w-44",
            cell: ({ statement, invoice }) => (
              <Button
                variant="secondary"
                size="xs"
                onClick={() =>
                  onPay({
                    invoiceId: invoice.invoice.id,
                    label: `${formatPeriod(statement.periodStart, statement.periodEnd)} の自賠責の明細書`,
                  })
                }
              >
                請求と領収
              </Button>
            ),
          },
        ]}
      />
    </Section>
  );
}

function Actions({ href, onPay }: { href: string; onPay?: () => void }) {
  return (
    <span className="flex gap-1.5">
      {onPay && (
        <Button variant="secondary" size="xs" onClick={onPay}>
          請求と領収
        </Button>
      )}
      <Link href={href} className={buttonVariants({ variant: "secondary", size: "xs" })}>
        会計を開く
      </Link>
    </span>
  );
}

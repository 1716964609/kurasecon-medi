"use client";

import { ChevronLeftIcon, ChevronRightIcon, LockIcon, LockOpenIcon } from "lucide-react";
import Link from "next/link";
import { use, useState } from "react";
import { CLOSE, FormDialog } from "@/components/form-dialog";
import { NotFoundMessage } from "@/components/not-found-message";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { createCalendar, daysIn } from "@/fake/cost-calendar";
import { useFakeStore } from "@/fake/store";
import { BUNDLINGS, type Bundling, type CostCalendar, type CostRow } from "@/fake/types";
import { AccidentNotices, AccidentPayer, useAccidentChecks } from "@/fake/screens/billing/accident-share";
import { InvoiceDialog } from "@/fake/screens/billing/invoice-dialog";
import { ConflictList, ProblemList } from "@/fake/screens/billing/problem-list";
import { DpcDialog } from "@/fake/screens/dpc/dpc-dialog";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { insuranceNames } from "@/fake/screens/billing/insurance-burden";
import { bedLabel, departmentOn, wardOf } from "@/fake/screens/wards/stay";
import { addDays, addMonths, formatDateTime, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { CalendarTable } from "./calendar-table";
import { DayDialog } from "./day-dialog";
import { calculateTotals, invoiceState, openProblemsOf } from "./totals";
import { useCalendars } from "./use-calendars";

type Params = Promise<{ hospitalizationId: string; month: string }>;

/** S20 コストカレンダー（UC-063～066） */
export function CalendarScreen({ params }: { params: Params }) {
  const { hospitalizationId, month } = use(params);
  const { data, update } = useFakeStore();
  const stay = data.hospitalizations.find((h) => h.id === hospitalizationId);
  const calendar = data.costCalendars.find((c) => c.hospitalizationId === hospitalizationId && c.month === month);

  if (!stay)
    return <NotFoundMessage message="この入院は見つかりません。" href="/billing/inpatient" back="入院計算に戻る" />;
  if (!calendar) {
    const lastDay = `${month}-${String(daysIn(month)).padStart(2, "0")}`;
    const canCreate = !!stay.admittedOn && stay.admittedOn <= lastDay && month <= data.now.slice(0, 7);
    return (
      <main className="flex flex-1 flex-col items-center justify-center gap-4">
        <p>{formatMonth(month)}のコストカレンダーは、まだありません。</p>
        {canCreate && (
          <Button
            onClick={() =>
              update((d) => ({
                costCalendars: [
                  ...d.costCalendars,
                  createCalendar(stay, month, lastDay < d.now ? lastDay : addDays(d.now, -1), {
                    orders: d.orders,
                    masters: d,
                  }),
                ],
              }))
            }
          >
            この月を作る
          </Button>
        )}
        <Link href="/billing/inpatient" className={buttonVariants({ variant: "secondary" })}>
          入院計算に戻る
        </Link>
      </main>
    );
  }
  return <Calendar key={calendar.id} calendar={calendar} />;
}

type Dialog = { kind: "日"; day: number } | { kind: "行"; row: CostRow } | { kind: "取り込み" | "DPC" | "履歴" };

function Calendar({ calendar }: { calendar: CostCalendar }) {
  const { data } = useFakeStore();
  const { edit, replace, sync, createInvoices, blockReason, deleteInvoice } = useCalendars();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [openInvoiceId, setOpenInvoiceId] = useState<string | null>(null);

  const today = data.now.slice(0, 10);
  const stay = data.hospitalizations.find((h) => h.id === calendar.hospitalizationId)!;
  const patient = data.patients.find((p) => p.id === stay.patientId)!;
  const ward = wardOf(data, stay);
  const invoice = data.invoices.find((i) => i.costCalendarId === calendar.id);
  const state = invoiceState(data, calendar, invoice);
  const totals = calculateTotals(data, calendar, patient);
  const previous = data.costCalendars.find(
    (c) => c.hospitalizationId === stay.id && c.month === addMonths(`${calendar.month}-01`, -1).slice(0, 7),
  );
  const insurances = insuranceNames(data, patient, calendar.syncedUntil);
  const canEdit = !calendar.isLocked;
  const accidentChecks = useAccidentChecks(
    patient,
    calendar.syncedUntil,
    calendar.rows.filter((row) => row.unit === "点").map((row) => row.insurance),
  );
  const accidentShares = totals.shares.filter((share) => share.accident);
  const blocked = blockReason(calendar);
  const openProblems = openProblemsOf(calendar);
  const openConflicts = calendar.conflicts.filter((c) => !c.resolution);
  const inStay = (date: string) =>
    stay.admittedOn! <= date &&
    (!stay.dischargedOn || date <= stay.dischargedOn) &&
    date <= (stay.dischargedOn ?? today);
  const hrefOf = (months: number) =>
    `/billing/inpatient/${stay.id}/${addMonths(`${calendar.month}-01`, months).slice(0, 7)}`;

  /** 前の月に手で足した行を、同じ回数で写す（UC-065 の A3） */
  function copyFromPrevious() {
    const copied = previous!.rows
      .filter((row) => !row.isAuto)
      .map((row, index) => ({ ...row, id: `copy-${calendar.revisions.length}-${index}` }));
    edit(calendar, { rows: [...calendar.rows, ...copied] });
  }

  return (
    <main className="flex min-w-0 flex-1 flex-col overflow-hidden">
      <header className="flex flex-wrap items-center gap-x-4 gap-y-2 px-7 pt-5 pb-4">
        <div>
          <div className="flex items-center gap-2.5">
            <h1 className="text-2xl font-bold">{patient.name}</h1>
            <CautionBadges patientId={patient.id} />
            <Badge variant="secondary">{insurances[0]}</Badge>
          </div>
          <p className="text-muted-foreground">
            <span className="mr-3 font-bold text-foreground">{patient.patientNumber}</span>
            {bedLabel(data, stay.roomId, stay.bed)}　入院 {formatShortDate(stay.admittedOn!)}
            {stay.dischargedOn && `　退院 ${formatShortDate(stay.dischargedOn)}`}
          </p>
        </div>
        <nav aria-label="月" className="ml-4 flex items-center gap-1">
          <Link href={hrefOf(-1)} aria-label="前の月" className={buttonVariants({ variant: "ghost", size: "icon" })}>
            <ChevronLeftIcon aria-hidden />
          </Link>
          <span className="min-w-26 text-center font-heading text-xl font-semibold">{formatMonth(calendar.month)}</span>
          <Link href={hrefOf(1)} aria-label="次の月" className={buttonVariants({ variant: "ghost", size: "icon" })}>
            <ChevronRightIcon aria-hidden />
          </Link>
        </nav>
        <Badge variant={invoice ? (state === "請求作成後変更あり" ? "problem" : "done") : "outline"}>{state}</Badge>
        <div className="ml-auto flex gap-2">
          {ward?.isDpc && (
            <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "DPC" })}>
              DPC 分類
            </Button>
          )}
          <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "履歴" })}>
            履歴
          </Button>
          <Button
            variant="secondary"
            size="sm"
            disabled={!canEdit || !previous?.rows.some((row) => !row.isAuto)}
            title="前の月に手で足した項目を写します"
            onClick={copyFromPrevious}
          >
            前の月から写す
          </Button>
          <Button variant="secondary" size="sm" disabled={!canEdit} onClick={() => setDialog({ kind: "取り込み" })}>
            費用を取り込む
          </Button>
          <Button
            variant={calendar.isLocked ? "default" : "secondary"}
            size="sm"
            aria-pressed={calendar.isLocked}
            onClick={() => replace(calendar.id, (c) => ({ ...c, isLocked: !c.isLocked }))}
          >
            {calendar.isLocked ? <LockIcon aria-hidden /> : <LockOpenIcon aria-hidden />}
            {calendar.isLocked ? "ロック中" : "ロックする"}
          </Button>
        </div>
      </header>

      <div className="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto px-7 pb-6">
        <CalendarTable
          calendar={calendar}
          bands={[
            { label: "病棟", valueOn: (date) => (inStay(date) ? `${ward?.name}` : "") },
            { label: "保険", valueOn: (date) => (inStay(date) ? insurances[0] : "") },
            { label: "診療科", valueOn: (date) => (inStay(date) ? departmentOn(stay, date) : "") },
          ]}
          today={today}
          canEdit={canEdit}
          onChange={(rows) => edit(calendar, { rows })}
          onOpenDay={(day) => setDialog({ kind: "日", day })}
          onOpenRow={(row) => setDialog({ kind: "行", row })}
        />
        {(openProblems.length > 0 || openConflicts.length > 0 || accidentChecks.names.length > 0) && (
          <div className="grid grid-cols-2 items-start gap-3 xl:grid-cols-3">
            {accidentShares.map((share) => (
              <section key={share.name} aria-label={share.name} className="rounded-lg bg-muted px-4 py-3">
                <h2 className="mb-1.5 font-bold">{share.name}</h2>
                <AccidentPayer share={share} />
              </section>
            ))}
            <AccidentNotices
              patient={patient}
              checks={accidentChecks}
              onAssign={
                canEdit
                  ? (name) =>
                      edit(calendar, {
                        rows: calendar.rows.map((row) =>
                          row.unit === "点" || (row.code === "97" && name.startsWith("自賠責"))
                            ? { ...row, insurance: row.insurance ?? name }
                            : row,
                        ),
                      })
                  : undefined
              }
            />
            <ConflictList
              conflicts={calendar.conflicts}
              onResolve={(conflict, resolution) =>
                edit(calendar, {
                  conflicts: calendar.conflicts.map((c) => (c.id === conflict.id ? { ...c, resolution } : c)),
                })
              }
            />
            <ProblemList
              problems={openProblems}
              onResolve={(problem) =>
                edit(calendar, {
                  problems: calendar.problems.map((p) => (p.id === problem.id ? { ...p, isResolved: true } : p)),
                })
              }
            />
          </div>
        )}
      </div>

      <footer className="flex flex-none items-center gap-7 bg-panel px-7 py-3.5">
        <dl className="flex gap-7">
          <Total label="合計点数" value={`${formatNumber(totals.points)}点`} />
          <Total
            label={totals.isCapped ? "保険の自己負担（上限額まで）" : "保険の自己負担"}
            value={formatYen(totals.insured)}
          />
          <Total label="食事" value={formatYen(totals.meals)} />
          <Total label="保険外" value={formatYen(totals.uninsured)} />
          <Total label={invoice ? "請求額の計算" : "概算"} value={formatYen(totals.total)} strong />
        </dl>
        <p className="ml-auto text-right text-xs text-muted-foreground">
          {blocked && !invoice ? (
            <span className="text-problem">{blocked}</span>
          ) : (
            <>
              {formatShortDate(calendar.syncedUntil)} の分まで取り込み済み
              <br />
              点数と金額は見本です
            </>
          )}
        </p>
        {invoice && state !== "請求作成後変更あり" ? (
          <div className="flex gap-2">
            {invoice.payments.length === 0 && (
              <Button variant="secondary" size="lg" onClick={() => deleteInvoice(invoice)}>
                請求を取り消す
              </Button>
            )}
            <Button size="lg" onClick={() => setOpenInvoiceId(invoice.id)}>
              請求と領収
            </Button>
          </div>
        ) : (
          <Button size="lg" disabled={blocked !== undefined} onClick={() => createInvoices([calendar])}>
            {invoice ? "請求を作り直す" : "この月の請求を作る"}
          </Button>
        )}
      </footer>

      {dialog?.kind === "日" && (
        <DayDialog
          calendar={calendar}
          insurances={insurances}
          day={dialog.day}
          onClose={() => setDialog(null)}
          onSave={(rows) => {
            edit(calendar, { rows });
            setDialog(null);
          }}
        />
      )}
      {dialog?.kind === "行" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title={dialog.row.name}
          description={
            dialog.row.bundledInto
              ? `${dialog.row.bundledInto}に含まれる費用なので、初めは別に算定しません。`
              : "この項目を、どう算定するかを決めます。診療科を選ばないと、その日の担当の診療科になります。"
          }
          fields={[
            { name: "bundling", label: "包括の有無", type: "select", options: BUNDLINGS, required: true },
            {
              name: "insurance",
              label: "保険",
              type: "select",
              options: insurances,
              required: true,
              width: "half",
              when: () => dialog.row.unit === "点" || dialog.row.code === "97",
            },
            { name: "department", label: "診療科", type: "select", options: data.departments, width: "half" },
            { name: "isDeleted", label: "この項目を消す", type: "check" },
          ]}
          initial={{
            bundling: dialog.row.bundling,
            insurance: dialog.row.insurance ?? insurances[0],
            department: dialog.row.department ?? "",
          }}
          onSave={({ bundling, insurance, department, isDeleted }) => {
            edit(calendar, {
              rows: isDeleted
                ? calendar.rows.filter((row) => row.id !== dialog.row.id)
                : calendar.rows.map((row) =>
                    row.id === dialog.row.id
                      ? {
                          ...row,
                          bundling: bundling as Bundling,
                          insurance: insurance === insurances[0] ? undefined : insurance,
                          department: department || undefined,
                        }
                      : row,
                  ),
            });
            setDialog(null);
          }}
        />
      )}
      {dialog?.kind === "取り込み" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="費用を取り込む"
          description="自動で入れた項目は作り直します。手で足した項目は残ります。"
          fields={[{ name: "until", label: "この日まで", type: "date", required: true }]}
          initial={{ until: today.startsWith(calendar.month) ? today : calendar.syncedUntil }}
          validate={({ until }) => ({
            until: !until.startsWith(calendar.month)
              ? `${formatMonth(calendar.month)}の日付を選んでください。`
              : until > today
                ? "未来の日付は選べません。"
                : undefined,
          })}
          action="取り込む"
          onSave={({ until }) => {
            sync(calendar, until);
            setDialog(null);
          }}
        />
      )}
      {dialog?.kind === "履歴" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="変更の履歴"
          description="前の状態には戻せません。"
          fields={[]}
          action={CLOSE}
          note={() =>
            calendar.revisions.length === 0 ? (
              <p className="text-muted-foreground">変更はまだありません。</p>
            ) : (
              <ul className="divide-y rounded-lg bg-muted px-4 py-1">
                {[...calendar.revisions].reverse().map((revision, index) => (
                  <li key={index} className="flex gap-3 py-2">
                    <span className="text-muted-foreground">{formatDateTime(revision.at)}</span>
                    {revision.trigger}
                    <span className="text-muted-foreground">{revision.by}</span>
                    <span className="ml-auto">
                      {revision.difference > 0 && "+"}
                      {formatNumber(revision.difference)}点
                    </span>
                  </li>
                ))}
              </ul>
            )
          }
          onSave={() => setDialog(null)}
        />
      )}
      <DpcDialog stay={dialog?.kind === "DPC" ? stay : null} onClose={() => setDialog(null)} />
      <InvoiceDialog invoiceId={openInvoiceId} onClose={() => setOpenInvoiceId(null)} />
    </main>
  );
}

function Total({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <div>
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className={strong ? "text-xl font-bold" : "text-base font-medium"}>{value}</dd>
    </div>
  );
}

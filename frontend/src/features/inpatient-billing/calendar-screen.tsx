"use client";

import { ChevronLeftIcon, ChevronRightIcon, LockIcon, LockOpenIcon } from "lucide-react";
import Link from "next/link";
import { use, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { CLOSE, FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { NotFoundMessage } from "@/components/not-found-message";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { useCombinations } from "@/features/billing/accounting";
import { ownPrice } from "@/features/billing/own-price";
import { PaymentDialog } from "@/features/billing/payment-dialog";
import { isBlocking, ProblemList } from "@/features/billing/problem-list";
import { useHints, useHintsStarted } from "@/features/hints/hint";
import { useAccountingInquiries } from "@/features/hints/inquiry";
import { RevisionList } from "@/features/billing/revision-list";
import { AccidentPayer } from "@/features/billing/accident-charge";
import { UnitDialog } from "@/features/billing/unit-dialog";
import { AlertBadges } from "@/features/patient/alert-badges";
import { formatBed } from "@/features/wards/bed";
import { graphql } from "@/gql";
import type { CostCalendarsQuery } from "@/gql/graphql";
import { addMonths, formatMonth, formatShortDate, toLocal } from "@/lib/format";
import { useAllWards, useDepartments, useIsDpcWard } from "@/lib/masters";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { CALENDARS, daysOf, useCalendar, type CalendarRow, type CalendarView } from "./calendar";
import { CalendarTable } from "./calendar-table";
import { CopyDialog } from "./copy-dialog";
import { DayDialog } from "./day-dialog";
import { DpcDialog } from "./dpc-dialog";
import { EstimateDialog } from "./estimate-dialog";
import { CANCEL_INVOICE, CONFIRM_INVOICES, CREATE_INVOICE, DRAFT } from "./invoice";

const IMPORT = graphql(`
  mutation ImportInpatientCosts($hospitalizationId: Long!, $from: Date, $to: Date) {
    importInpatientCosts(hospitalizationId: $hospitalizationId, from: $from, to: $to) {
      id
    }
  }
`);

const CHANGE_COUNTS = graphql(`
  mutation ChangeCalendarCounts($unitId: Long!, $counts: [DailyCountInput!]!) {
    changeCalendarCounts(calculationUnitId: $unitId, counts: $counts) {
      totalPoints
    }
  }
`);

const CHANGE_ROW = graphql(`
  mutation ChangeCalendarRow($change: CalendarUnitChangeInput!) {
    changeCalendarRow(change: $change) {
      totalPoints
    }
  }
`);

const LOCK = graphql(`
  mutation LockCostCalendar($id: Long!) {
    lockCostCalendar(id: $id) {
      isLocked
    }
  }
`);

const UNLOCK = graphql(`
  mutation UnlockCostCalendar($id: Long!) {
    unlockCostCalendar(id: $id) {
      isLocked
    }
  }
`);

const RESOLVE_CONFLICT = graphql(`
  mutation ResolveInpatientCostConflict($id: Long!, $resolution: CostSyncConflictResolution!) {
    resolveInpatientCostConflict(conflictId: $id, resolution: $resolution) {
      totalPoints
    }
  }
`);

const SET_INSURANCE = graphql(`
  mutation SetHospitalizationInsurance($id: Long!, $combinationId: Long!, $startDate: Date!) {
    setHospitalizationInsurance(hospitalizationId: $id, insuranceCombinationId: $combinationId, startDate: $startDate) {
      insuranceName
    }
  }
`);

const DELETE_CALENDAR = graphql(`
  mutation DeleteCostCalendar($id: Long!) {
    deleteCostCalendar(id: $id)
  }
`);

const REVISIONS = graphql(`
  query CostCalendarRevisions($calendarId: Long!) {
    costCalendarRevisions(calendarId: $calendarId) {
      ...RevisionFields
    }
  }
`);

/** この月の請求。カレンダーには入っていないので、入院計算の一覧から探す */
const INVOICE = graphql(`
  query CalendarInvoice($yearMonth: String!) {
    inpatientBillings(yearMonth: $yearMonth) {
      state
      calendar {
        id
      }
      invoice {
        ...InvoiceFields
      }
    }
  }
`);

type Params = Promise<{ hospitalizationId: string; month: string }>;

/** S20 コストカレンダー（UC-063～066） */
export function CalendarScreen({ params }: { params: Params }) {
  const { hospitalizationId, month } = use(params);
  const now = useNow();
  return now && <CalendarLoader hospitalizationId={Number(hospitalizationId)} month={month} now={now} />;
}

function CalendarLoader({ hospitalizationId, month, now }: { hospitalizationId: number; month: string; now: string }) {
  const query = useData(CALENDARS, { hospitalizationId });
  const calendar = query.data?.costCalendars.find(({ yearMonth }) => yearMonth === month);
  const calendarQuery = useCalendar(calendar?.id);
  if (query.error?.code === "NOT_FOUND" || Number.isNaN(hospitalizationId)) {
    return <NotFoundMessage message="この入院は見つかりません。" href="/billing/inpatient" back="入院計算に戻る" />;
  }
  return (
    <Loaded query={query}>
      {(stay) =>
        calendar ? (
          <Loaded query={calendarQuery}>
            {({ costCalendar }) => <Calendar key={calendar.id} view={costCalendar} stay={stay} now={now} />}
          </Loaded>
        ) : (
          <MissingCalendar stay={stay} month={month} now={now} />
        )
      }
    </Loaded>
  );
}

/** 入院している期間の、この月の初めと終わり */
function periodIn(month: string, { hospitalization }: CostCalendarsQuery["hospitalization"], today: string) {
  const dates = daysOf(month);
  const from = [dates[0], hospitalization.admittedOn ?? "9999"].sort()[1];
  const to = [dates[dates.length - 1], hospitalization.dischargedOn ?? today, today].sort()[0];
  return from <= to ? { from, to } : undefined;
}

function MissingCalendar({ stay, month, now }: { stay: CostCalendarsQuery; month: string; now: string }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const period = periodIn(month, stay.hospitalization, now.slice(0, 10));
  const hospitalizationId = stay.hospitalization.hospitalization.id;
  return (
    <main className="flex flex-1 flex-col items-center justify-center gap-4">
      <p>{formatMonth(month)}のコストカレンダーは、まだありません。</p>
      <Refusal reasons={reasons} />
      {period && (
        <Button disabled={isSending} onClick={() => submit(() => act(IMPORT, { hospitalizationId, ...period }))}>
          費用を取り込んで作る
        </Button>
      )}
      <Link href="/billing/inpatient" className={buttonVariants({ variant: "secondary" })}>
        入院計算に戻る
      </Link>
    </main>
  );
}

type Dialog =
  | { kind: "日"; date: string }
  | { kind: "行"; row: CalendarRow }
  | { kind: "取り込み" | "DPC" | "履歴" | "複製" | "保険" | "概算" | "削除" | "負担額" | "請求と領収" };

function Calendar({ view, stay, now }: { view: CalendarView; stay: CostCalendarsQuery; now: string }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);

  const today = now.slice(0, 10);
  const { id: calendarId, yearMonth, isLocked } = view.calendar;
  const { hospitalization, patient, alerts, ward, insuranceName } = stay.hospitalization;
  const previousMonth = addMonths(`${yearMonth}-01`, -1).slice(0, 7);
  const previous = stay.costCalendars.find((calendar) => calendar.yearMonth === previousMonth);
  const combinations = useCombinations(
    patient.id,
    daysOf(yearMonth).at(-1)! < today ? daysOf(yearMonth).at(-1)! : today,
  );
  const departments = useDepartments(`${yearMonth}-01`);
  const wards = useAllWards();
  const usesDpc = useIsDpcWard(ward?.name);
  const billing = useData(INVOICE, { yearMonth }).data?.inpatientBillings.find((b) => b.calendar.id === calendarId);
  const invoice = billing?.invoice?.invoice;
  const hasPayment = Number(billing?.invoice?.paidAmount ?? 0) !== 0;
  const isInStay = (date: string) =>
    hospitalization.admittedOn !== null &&
    hospitalization.admittedOn <= date &&
    date <= (hospitalization.dischargedOn ?? today);
  const wardOn = (date: string) =>
    stay.movementHistory.locations.findLast(
      ({ isCompleted, movedAt }) => isCompleted && movedAt !== null && toLocal(movedAt).slice(0, 10) <= date,
    )?.wardId;
  const departmentOn = (date: string) =>
    stay.movementHistory.departments.findLast(({ isCompleted, startDate }) => isCompleted && (startDate ?? "") <= date)
      ?.departmentId;
  const problems = view.problems.filter(({ isDismissed }) => !isDismissed);
  const isStarted = useHintsStarted(daysOf(yearMonth).at(-1)!);
  const hints = useHints({ hospitalizationId: hospitalization.id }, isStarted);
  const inquiries = useAccountingInquiries({ costCalendarId: calendarId }, isStarted);
  const sum = (key: "insuranceAmount" | "mealAmount") =>
    view.charges.reduce((total, charge) => total + Number(charge[key]), 0);
  // 月の途中で単価が変わると、単価ごとに分かれて届く
  const notes = [
    view.charges.some(({ isLimited }) => isLimited) && "上限額まで",
    ...new Set(view.charges.map(ownPrice)),
  ].filter(Boolean);
  const blocked =
    billing?.state === "未作成"
      ? "月が終わるか、退院すると、請求を作れます。"
      : problems.some(isBlocking) || view.conflicts.length > 0 || view.missingDates.length > 0
        ? "赤い問題、競合、取り込んでいない日があると、請求を作れません。"
        : undefined;
  const hrefOf = (months: number) =>
    `/billing/inpatient/${hospitalization.id}/${addMonths(`${yearMonth}-01`, months).slice(0, 7)}`;

  return (
    <main className="flex min-w-0 flex-1 flex-col overflow-hidden">
      <header className="flex flex-wrap items-center gap-x-4 gap-y-2 px-7 pt-5 pb-4">
        <div>
          <div className="flex items-center gap-2.5">
            <h1 className="text-2xl font-bold">{patient.name}</h1>
            <AlertBadges patientId={patient.id} alerts={alerts} />
            <Badge variant="secondary">{insuranceName}</Badge>
          </div>
          <p className="text-muted-foreground">
            <span className="mr-3 font-bold text-foreground">{patient.patientNumber}</span>
            {formatBed(stay.hospitalization)}　入院{" "}
            {hospitalization.admittedOn && formatShortDate(hospitalization.admittedOn)}
            {hospitalization.dischargedOn && `　退院 ${formatShortDate(hospitalization.dischargedOn)}`}
          </p>
        </div>
        <nav aria-label="月" className="ml-4 flex items-center gap-1">
          <Link href={hrefOf(-1)} aria-label="前の月" className={buttonVariants({ variant: "ghost", size: "icon" })}>
            <ChevronLeftIcon aria-hidden />
          </Link>
          <span className="min-w-26 text-center font-heading text-xl font-semibold">{formatMonth(yearMonth)}</span>
          <Link href={hrefOf(1)} aria-label="次の月" className={buttonVariants({ variant: "ghost", size: "icon" })}>
            <ChevronRightIcon aria-hidden />
          </Link>
        </nav>
        {billing && (
          <Badge variant={!invoice ? "outline" : invoice.status === "請求後変更" ? "problem" : "done"}>
            {billing.state}
          </Badge>
        )}
        <div className="ml-auto flex flex-wrap gap-2">
          {usesDpc && (
            <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "DPC" })}>
              DPC 分類
            </Button>
          )}
          <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "履歴" })}>
            履歴
          </Button>
          <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "概算" })}>
            概算
          </Button>
          <Button variant="secondary" size="sm" disabled={isLocked} onClick={() => setDialog({ kind: "保険" })}>
            保険を変える
          </Button>
          <Button
            variant="secondary"
            size="sm"
            disabled={isLocked || !previous}
            title={previous ? undefined : "前の月のコストカレンダーがありません"}
            onClick={() => setDialog({ kind: "複製" })}
          >
            前の月から写す
          </Button>
          <Button variant="secondary" size="sm" disabled={isLocked} onClick={() => setDialog({ kind: "取り込み" })}>
            費用を取り込む
          </Button>
          <Button
            variant={isLocked ? "default" : "secondary"}
            size="sm"
            aria-pressed={isLocked}
            disabled={isSending}
            onClick={() => submit(() => (isLocked ? act(UNLOCK, { id: calendarId }) : act(LOCK, { id: calendarId })))}
          >
            {isLocked ? <LockIcon aria-hidden /> : <LockOpenIcon aria-hidden />}
            {isLocked ? "ロック中" : "ロックする"}
          </Button>
        </div>
      </header>

      <div className="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto px-7 pb-6">
        <div className="empty:hidden">
          <Refusal reasons={reasons} />
        </div>
        <CalendarTable
          view={view}
          bands={[
            {
              label: "病棟",
              valueOn: (date) =>
                isInStay(date) ? (wards.find((w) => w.ward.id === wardOn(date))?.ward.name ?? "") : "",
            },
            {
              label: "診療科",
              valueOn: (date) =>
                isInStay(date) ? (departments.find((d) => d.value === String(departmentOn(date)))?.label ?? "") : "",
            },
          ]}
          today={today}
          isInStay={isInStay}
          canEdit={!isLocked}
          onCount={(row, date, count) =>
            submit(() => act(CHANGE_COUNTS, { unitId: row.unit.id, counts: [{ date, count }] }))
          }
          onOpenDay={(date) => setDialog({ kind: "日", date })}
          onOpenRow={(row) => setDialog({ kind: "行", row })}
        />
        <div className="grid grid-cols-2 items-start gap-3 empty:hidden xl:grid-cols-3">
          {view.missingDates.length > 0 && (
            <Notice
              tone="problem"
              title="費用を取り込んでいない日があります"
              action={isLocked ? undefined : "取り込む"}
              onAction={() =>
                submit(() =>
                  act(IMPORT, {
                    hospitalizationId: hospitalization.id,
                    from: view.missingDates[0],
                    to: view.missingDates.at(-1),
                  }),
                )
              }
            >
              {view.missingDates.map(formatShortDate).join("、")}
            </Notice>
          )}
          {view.conflicts.map(({ conflict, serviceDate, orderKind }) => (
            <Notice key={conflict.id} tone="pending" title={`${formatShortDate(serviceDate)}　${conflict.reason}`}>
              {orderKind && <p>{orderKind}のオーダー</p>}
              <div className="mt-2 flex gap-2">
                {(["会計に取り込む", "取り込まない"] as const).map((resolution) => (
                  <Button
                    key={resolution}
                    variant="ghost"
                    size="sm"
                    className="bg-background font-bold hover:bg-background/70 hover:text-current"
                    disabled={isSending}
                    onClick={() => submit(() => act(RESOLVE_CONFLICT, { id: conflict.id, resolution }))}
                  >
                    {resolution}
                  </Button>
                ))}
              </div>
            </Notice>
          ))}
          {view.burdenProblems.map((problem) => (
            <Notice key={problem} tone="problem" title="負担額を計算できません">
              {problem}
            </Notice>
          ))}
          {view.charges.map(
            ({ accident, insuranceName: name }, index) =>
              accident && (
                <section key={index} aria-label={name} className="rounded-lg bg-muted px-4 py-3">
                  <h2 className="mb-1.5 font-bold">{name}</h2>
                  <AccidentPayer charge={accident} patientId={patient.id} />
                </section>
              ),
          )}
          <ProblemList
            problems={problems}
            isReadOnly={isLocked}
            hints={hints}
            inquiries={inquiries}
            canAsk={isStarted}
          />
        </div>
      </div>

      <footer className="flex flex-none items-center gap-7 bg-panel px-7 py-3.5">
        <dl className="flex gap-6 whitespace-nowrap">
          <Total label="合計点数" value={`${formatNumber(view.totalPoints + view.dpcPoints)}点`} />
          {view.dpcPoints > 0 && <Total label="うち DPC の包括" value={`${formatNumber(view.dpcPoints)}点`} />}
          <Total
            label={`自己負担${notes.length > 0 ? `（${notes.join("、")}）` : ""}`}
            value={formatYen(sum("insuranceAmount"))}
          />
          <Total label="食事" value={formatYen(sum("mealAmount"))} />
          <Total label="保険外" value={formatYen(Number(view.privateAmount))} />
          <Total label={invoice ? "今の計算" : "概算"} value={formatYen(Number(view.patientAmount))} strong />
        </dl>
        <p className="ml-auto max-w-56 text-right text-xs text-problem">
          {invoice
            ? invoice.status === "請求後変更" &&
              `請求のあとに費用が変わりました。${hasPayment ? "領収を削除してから、" : ""}請求を取り消して、作り直してください。`
            : blocked}
        </p>
        <div className="flex gap-2">
          {!invoice ? (
            <>
              <Button
                variant="secondary"
                size="lg"
                disabled={blocked !== undefined}
                onClick={() => setDialog({ kind: "負担額" })}
              >
                負担額を書き換える
              </Button>
              <Button
                size="lg"
                disabled={isSending || blocked !== undefined}
                onClick={() => submit(() => act(CREATE_INVOICE, { calendarId }))}
              >
                この月の請求を作る
              </Button>
            </>
          ) : (
            <>
              {!hasPayment && (
                <Button
                  variant="secondary"
                  size="lg"
                  disabled={isSending}
                  onClick={() => submit(() => act(CANCEL_INVOICE, { id: invoice.id }))}
                >
                  請求を取り消す
                </Button>
              )}
              {invoice.status === DRAFT ? (
                <Button
                  size="lg"
                  disabled={isSending}
                  onClick={() => submit(() => act(CONFIRM_INVOICES, { ids: [invoice.id] }))}
                >
                  {formatYen(Number(billing!.invoice!.amount))} で確定
                </Button>
              ) : (
                <Button size="lg" onClick={() => setDialog({ kind: "請求と領収" })}>
                  請求と領収
                </Button>
              )}
            </>
          )}
        </div>
      </footer>

      {dialog?.kind === "日" && (
        <DayDialog
          calendarId={calendarId}
          patientId={patient.id}
          date={dialog.date}
          combinations={combinations}
          departments={departments}
          canEdit={!isLocked}
          onClose={close}
        />
      )}
      {dialog?.kind === "行" && !isLocked && (
        <UnitDialog
          unit={dialog.row}
          description={`${formatMonth(yearMonth)}の、この項目を付けたすべての日を、同じように直します。`}
          combinations={combinations}
          departments={departments}
          onClose={close}
          onSave={({ unit, departmentId, items }) =>
            act(CHANGE_ROW, { change: { calculationUnitId: dialog.row.unit.id, ...unit, departmentId, items } })
          }
        />
      )}
      {dialog?.kind === "複製" && previous && (
        <CopyDialog calendarId={calendarId} previousId={previous.id} onClose={close} />
      )}
      {dialog?.kind === "取り込み" && (
        <FormDialog
          open
          onOpenChange={close}
          title="費用を取り込む"
          description="取り込んだ項目への変更は、元に戻ります。残したいときは、先にロックしてください。"
          fields={[
            { name: "from", label: "この日から", type: "date", required: true, width: "half" },
            { name: "to", label: "この日まで", type: "date", required: true, width: "half" },
          ]}
          initial={periodIn(yearMonth, stay.hospitalization, today)}
          action="取り込む"
          onSave={async ({ from, to }) => {
            await act(IMPORT, { hospitalizationId: hospitalization.id, from, to });
            close();
          }}
        />
      )}
      {dialog?.kind === "保険" && (
        <FormDialog
          open
          onOpenChange={close}
          title="入院の保険を変える"
          description={`今は「${insuranceName}」です。取り込んだ後の費用は、取り込み直すと新しい保険になります。`}
          fields={[
            {
              name: "combination",
              label: "保険",
              type: "select",
              options: combinations.map(({ id, name }) => ({ value: String(id), label: name })),
              required: true,
            },
            { name: "startDate", label: "この日から", type: "date", required: true },
          ]}
          initial={{ startDate: hospitalization.admittedOn ?? today }}
          onSave={async ({ combination, startDate }) => {
            await act(SET_INSURANCE, {
              id: hospitalization.id,
              combinationId: Number(combination),
              startDate,
            });
            close();
          }}
        />
      )}
      {dialog?.kind === "負担額" && (
        <FormDialog
          open
          onOpenChange={close}
          title="負担額を書き換えて請求を作る"
          description="システムが計算できない制度のときに使います。レセプトには影響しません。"
          fields={[
            { name: "amount", label: "保険診療の負担額", type: "number", unit: "円", width: "half" },
            { name: "meal", label: "食事の標準負担額", type: "number", unit: "円", width: "half" },
          ]}
          initial={{ amount: String(sum("insuranceAmount")), meal: String(sum("mealAmount")) }}
          action="請求を作る"
          onSave={async ({ amount, meal }) => {
            await act(CREATE_INVOICE, {
              calendarId,
              overriddenAmount: amount === "" || Number(amount) === sum("insuranceAmount") ? null : amount,
              overriddenMealAmount: meal === "" || Number(meal) === sum("mealAmount") ? null : meal,
            });
            close();
          }}
        />
      )}
      {dialog?.kind === "履歴" && (
        <Revisions
          calendarId={calendarId}
          onDelete={isLocked || invoice ? undefined : () => setDialog({ kind: "削除" })}
          onClose={close}
        />
      )}
      <ConfirmDialog
        open={dialog?.kind === "削除"}
        onOpenChange={close}
        title="この月のコストカレンダーを削除しますか"
        description="入院を取り消す前にだけ使います。元には戻せません。"
        action="削除する"
        onConfirm={() => act(DELETE_CALENDAR, { id: calendarId })}
      />
      {dialog?.kind === "DPC" && <DpcDialog hospitalizationId={hospitalization.id} onClose={close} />}
      {dialog?.kind === "概算" && (
        <EstimateDialog
          hospitalizationId={hospitalization.id}
          patientName={patient.name}
          through={hospitalization.dischargedOn ?? today}
          onClose={close}
        />
      )}
      {dialog?.kind === "請求と領収" && invoice && (
        <PaymentDialog invoiceId={invoice.id} label={`${formatMonth(yearMonth)}分の入院`} onClose={close} />
      )}
    </main>
  );
}

function Revisions({
  calendarId,
  onDelete,
  onClose,
}: {
  calendarId: number;
  onDelete?: () => void;
  onClose: () => void;
}) {
  const query = useData(REVISIONS, { calendarId });
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title="変更の履歴"
      description="前の状態には戻せません。"
      fields={[]}
      note={() => (
        <Loaded query={query}>
          {({ costCalendarRevisions }) => (
            <>
              <RevisionList revisions={costCalendarRevisions} />
              {onDelete && (
                <Button variant="ghost" size="sm" className="mt-3 text-problem hover:text-problem" onClick={onDelete}>
                  この月のコストカレンダーを削除
                </Button>
              )}
            </>
          )}
        </Loaded>
      )}
      action={CLOSE}
      onSave={onClose}
    />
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

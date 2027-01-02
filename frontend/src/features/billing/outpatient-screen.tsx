"use client";

import Link from "next/link";
import { use, useEffect, useEffectEvent, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { OptionSelect } from "@/components/form";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ChartPaper } from "@/components/chart-paper";
import { PatientBand } from "@/components/layout/patient-band";
import { usePatientBand } from "@/components/layout/patient-layout";
import { WorkLayout } from "@/components/layout/work-layout";
import { Loaded } from "@/components/loaded";
import { NotFoundMessage } from "@/components/not-found-message";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { OrderCard } from "@/features/orders/order-card";
import { useSessionOrders } from "@/features/orders/session-orders";
import { parseRecord } from "@/features/records/record-content";
import { graphql } from "@/gql";
import type { SessionAccountingQuery } from "@/gql/graphql";
import { ApiError } from "@/lib/api";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { AccidentPayer } from "./accident-charge";
import { isNonInsured, useCombinations, type Unit } from "./accounting";
import { AccountingSetDialog } from "./accounting-set-dialog";
import { AddUnit } from "./add-unit";
import { PendingOrders } from "./order-costs";
import { ownPrice } from "./own-price";
import { PaymentDialog } from "./payment-dialog";
import { isBlocking, ProblemList } from "./problem-list";
import { useHints, useHintsStarted } from "@/features/hints/hint";
import { useAccountingInquiries } from "@/features/hints/inquiry";
import { RevisionList } from "./revision-list";
import { UnitDialog } from "./unit-dialog";
import { UnitTable } from "./unit-table";

const ACCOUNTING = graphql(`
  query SessionAccounting($sessionId: Long!) {
    sessionAccounting(sessionId: $sessionId) {
      canConfirm
      totalPoints
      insuranceAmount
      privateAmount
      patientAmount
      accounting {
        id
        status
        visitKind
      }
      session {
        id
        status
        scheduledAt
        doctorId
        patientId
      }
      charges {
        insuranceCombinationId
        insuranceName
        points
        amount
        isLimited
        yenPerPoint
        accident {
          ...AccidentChargeFields
        }
      }
      specialCharges {
        kind
        medicineNames
        total
      }
      units {
        ...UnitFields
      }
      unimportedOrders {
        orderId
        kind
        reason
        isOtherDepartment
      }
      conflicts {
        orderId
        kind
        isCanceled
        conflict {
          reason
        }
      }
      problems {
        ...ProblemFields
      }
      invoice {
        ...InvoiceFields
      }
    }
    outpatientRecord(sessionId: $sessionId) {
      record {
        id
        content
      }
    }
  }
`);

const REVISIONS = graphql(`
  query AccountingRevisions($accountingId: Long!) {
    accountingRevisions(sessionAccountingId: $accountingId) {
      ...RevisionFields
    }
  }
`);

const OPEN = graphql(`
  mutation OpenSessionAccounting($sessionId: Long!) {
    openSessionAccounting(sessionId: $sessionId) {
      canConfirm
    }
  }
`);

const ADD_UNIT = graphql(`
  mutation AddCalculationUnit($accountingId: Long!, $input: CalculationUnitInput!) {
    addCalculationUnit(sessionAccountingId: $accountingId, input: $input) {
      canConfirm
    }
  }
`);

const UPDATE_UNIT = graphql(`
  mutation UpdateCalculationUnit($id: Long!, $input: CalculationUnitChangeInput!) {
    updateCalculationUnit(calculationUnitId: $id, input: $input) {
      canConfirm
    }
  }
`);

const UPDATE_ITEM = graphql(`
  mutation UpdateCalculationItem($id: Long!, $quantity: Decimal, $commentValue: String, $removesRate: Boolean) {
    updateCalculationItem(
      calculationItemId: $id
      quantity: $quantity
      commentValue: $commentValue
      removesRate: $removesRate
    ) {
      canConfirm
    }
  }
`);

const REMOVE_ITEMS = graphql(`
  mutation RemoveCalculationItems($ids: [Long!]!) {
    removeCalculationItems(calculationItemIds: $ids) {
      canConfirm
    }
  }
`);

const CHANGE_VISIT_KIND = graphql(`
  mutation ChangeVisitKind($accountingId: Long!, $visitKind: SessionAccountingVisitKind!) {
    changeVisitKind(sessionAccountingId: $accountingId, visitKind: $visitKind) {
      canConfirm
    }
  }
`);

const REIMPORT = graphql(`
  mutation ReimportSessionAccounting($accountingId: Long!) {
    reimportSessionAccounting(sessionAccountingId: $accountingId) {
      canConfirm
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmSessionAccounting($accountingId: Long!, $overriddenAmount: Decimal, $usesCalculatedAmount: Boolean) {
    confirmSessionAccounting(
      sessionAccountingId: $accountingId
      overriddenAmount: $overriddenAmount
      usesCalculatedAmount: $usesCalculatedAmount
    ) {
      difference
      sessionAccounting {
        invoice {
          invoice {
            id
          }
        }
      }
    }
  }
`);

const CANCEL = graphql(`
  mutation CancelAccountingConfirmation($accountingId: Long!) {
    cancelAccountingConfirmation(sessionAccountingId: $accountingId) {
      canConfirm
    }
  }
`);

const STATUS_VARIANT = { 未確定: "pending", 確定: "done", 要再確定: "problem" } as const;
const VISIT_KINDS = ["初診", "再診", "なし"] as const;

type Accounting = NonNullable<SessionAccountingQuery["sessionAccounting"]>;

/** S18 外来会計（UC-058、UC-059） */
export function OutpatientBillingScreen({ params }: { params: Promise<{ sessionId: string }> }) {
  const { sessionId } = use(params);
  const now = useNow();
  return now && <AccountingLoader key={sessionId} sessionId={Number(sessionId)} now={now} />;
}

/** 開くと、まだ取り込んでいないオーダーを取り込む（UC-058 の手順 1、2） */
function AccountingLoader({ sessionId, now }: { sessionId: number; now: string }) {
  const act = useAction();
  const query = useData(ACCOUNTING, { sessionId });
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const open = useEffectEvent(() =>
    act(OPEN, { sessionId }).catch((error) => {
      if (!(error instanceof ApiError)) throw error;
      setRefusal(error);
    }),
  );
  useEffect(() => {
    open();
  }, [sessionId]);

  const error = query.error ?? refusal;
  if (error && !query.data?.sessionAccounting) {
    return (
      <NotFoundMessage
        message={error.code === "NOT_FOUND" ? "この受付は見つかりません。" : error.message}
        href="/reception"
        back="外来受付に戻る"
      />
    );
  }
  return (
    <Loaded query={{ ...query, data: query.data?.sessionAccounting ?? undefined }}>
      {(accounting) => (
        <Billing accounting={accounting} note={query.data?.outpatientRecord.record?.content} now={now} />
      )}
    </Loaded>
  );
}

function Billing({ accounting, note, now }: { accounting: Accounting; note: string | undefined; now: string }) {
  const act = useAction();
  const staffName = useStaffName();
  const editing = useSubmit();
  const confirming = useSubmit();
  const [dialog, setDialog] = useState<"書き換え" | "取消" | "セット" | "取り込み直し" | null>(null);
  const [openUnit, setOpenUnit] = useState<Unit | null>(null);
  const [isPaying, setIsPaying] = useState(false);
  const [difference, setDifference] = useState<number | null>(null);

  const { session, charges, units, problems, invoice: view } = accounting;
  const { id: accountingId, status, visitKind } = accounting.accounting;
  const { patientId } = session;
  const on = toLocal(session.scheduledAt).slice(0, 10);
  const invoice = view?.invoice;
  // 書き換えた負担額は、確定するときに送る（UC-059 の A1）
  const [override, setOverride] = useState(invoice?.overriddenAmount ?? null);
  const band = usePatientBand(patientId, now.slice(0, 10)).data;
  const orders = useSessionOrders(session.id).data?.orders ?? [];
  const combinations = useCombinations(patientId, on);
  const revisions = useData(REVISIONS, { accountingId }).data?.accountingRevisions ?? [];
  const isStarted = useHintsStarted(on);
  const hints = useHints({ sessionId: session.id }, isStarted);
  const inquiries = useAccountingInquiries({ sessionAccountingId: accountingId }, isStarted);

  const calculated = Number(accounting.insuranceAmount);
  const insured = override === null ? calculated : Number(override);
  const isOverrideChanged = Number(invoice?.overriddenAmount ?? -1) !== Number(override ?? -1);
  const isConfirmed = status === "確定" && !isOverrideChanged;
  // 確定したあとは、割引も入った請求の額を見せる
  const total = isConfirmed && view ? Number(view.amount) : Number(accounting.patientAmount) - calculated + insured;
  const hasPayment = view ? Number(view.paidAmount) !== 0 : false;
  const hasPending = accounting.unimportedOrders.length + accounting.conflicts.length > 0;
  const hasBlocker = problems.some((problem) => isBlocking(problem));

  const edit = (action: () => Promise<unknown>) => editing.submit(action);
  /**
   * 項目をまとめて変えられる組合せ。まだその保険でない項目があるときだけ出す。
   * 事故の分（UC-082 の手順 2）と、使える公費が残っているときの公費の分
   */
  const insuredUnits = units.filter((unit) => !isNonInsured(unit));
  const hasUnusedSubsidy = problems.some(({ message }) => message.includes("使える公費があります"));
  const switchable = combinations.filter(
    ({ id, name, patientTrafficAccidentId }) =>
      (patientTrafficAccidentId !== null || (hasUnusedSubsidy && name.includes(" + "))) &&
      insuredUnits.some(({ unit }) => unit.insuranceCombinationId !== id),
  );
  const assignAll = (insuranceCombinationId: number) =>
    edit(async () => {
      const targets = insuredUnits.filter(({ unit }) => unit.insuranceCombinationId !== insuranceCombinationId);
      for (const { unit } of targets) {
        await act(UPDATE_UNIT, { id: unit.id, input: { insuranceCombinationId } }, [ACCOUNTING, REVISIONS]);
      }
    });
  const confirm = () =>
    confirming.submit(async () => {
      const { confirmSessionAccounting: result } = await act(CONFIRM, {
        accountingId,
        overriddenAmount: override,
        usesCalculatedAmount: override === null && invoice?.overriddenAmount != null,
      });
      setDifference(result.difference === null ? null : Number(result.difference));
      setIsPaying(true);
    });

  return (
    <WorkLayout
      band={band && <PatientBand data={band} currentTab="会計" />}
      past={
        <>
          <div className="flex flex-1 flex-col gap-3 overflow-y-auto py-6 pr-7">
            <div className="flex items-baseline gap-2.5">
              <h2 className="text-[1.0625rem] font-bold">外来診療録</h2>
              <span className="font-medium">{formatDateTime(toLocal(session.scheduledAt))}</span>
              <span className="ml-auto text-xs text-muted-foreground">医師 {staffName(session.doctorId)}</span>
            </div>
            <ChartPaper
              notes={
                <p className={cn("px-3 pb-3 whitespace-pre-wrap", note ? "ruled" : "py-3 text-muted-foreground")}>
                  {note ? parseRecord(note).text : "本文はありません。"}
                </p>
              }
              orders={orders.map((order) => (
                <OrderCard key={order.order.id} view={order} />
              ))}
            />
            <p className="text-xs text-muted-foreground">
              会計とオーダーが合わないときは、オーダーを正とします。先にオーダーを直してください。
            </p>
          </div>
        </>
      }
      panelLabel="請求"
      panel={
        <>
          <dl className="flex flex-col gap-2 px-1 pb-1">
            <Amount label="合計点数" value={`${formatNumber(accounting.totalPoints)}点`} />
            {charges.map((charge, index) => (
              <div key={index} className="flex flex-col gap-1">
                <Amount
                  label={`${charge.insuranceName}${charge.isLimited ? "（上限額まで）" : ""}${ownPrice(charge) ? `（${ownPrice(charge)}）` : ""}`}
                  value={`${charges.length > 1 ? `${formatNumber(charge.points)}点　` : ""}${formatYen(Number(charge.amount))}`}
                />
                <AccidentPayer charge={charge.accident} patientId={patientId} />
              </div>
            ))}
            {Number(accounting.privateAmount) > 0 && (
              <Amount label="保険外" value={formatYen(Number(accounting.privateAmount))} />
            )}
            {accounting.specialCharges.map((charge, index) => (
              <Amount key={index} label={charge.kind} value={formatYen(Number(charge.total))} />
            ))}
            <div className="border-t pt-2">
              <dt>請求額</dt>
              <dd className="text-right text-2xl font-bold">{formatYen(total)}</dd>
            </div>
          </dl>
          {override !== null && (
            <Notice tone="info">
              保険診療の負担額を {formatYen(insured)} に書き換えます。計算では {formatYen(calculated)} です。
            </Notice>
          )}
          {difference !== null && difference !== 0 && (
            <Notice tone="info">前回の請求より {formatSigned(difference)}です。</Notice>
          )}
          <ActionGroup>
            <ActionItem onClick={() => setDialog("書き換え")}>負担額を書き換える</ActionItem>
            <ActionItem onClick={() => setDialog("取り込み直し")}>取り込み直す</ActionItem>
            {switchable.map(({ id, name }) => (
              <ActionItem key={id} disabled={editing.isSending} onClick={() => assignAll(id)}>
                すべて「{name}」にする
              </ActionItem>
            ))}
            {invoice && (
              <ActionItem
                disabled={hasPayment}
                title={hasPayment ? "先に領収を取り消してください" : undefined}
                onClick={() => setDialog("取消")}
              >
                確定を取り消す
              </ActionItem>
            )}
          </ActionGroup>
          <div className="mt-auto flex flex-col gap-2.5 pt-6">
            {(hasPending || hasBlocker) && (
              <p className="px-1 text-xs text-problem">
                {hasPending
                  ? "決めていないオーダーがあるので、確定できません。"
                  : "赤い問題があるので、確定できません。"}
              </p>
            )}
            <Refusal reasons={confirming.reasons} />
            {isConfirmed ? (
              <Button key="open" size="lg" autoFocus onClick={() => setIsPaying(true)}>
                請求と領収
              </Button>
            ) : (
              <Button
                key="confirm"
                size="lg"
                autoFocus
                disabled={!accounting.canConfirm || confirming.isSending}
                onClick={confirm}
              >
                確定して請求
              </Button>
            )}
            <Link
              href={`/patients/${patientId}/billing`}
              className={buttonVariants({ variant: "outline", className: "border-transparent" })}
            >
              患者の会計を見る
            </Link>
            <Link
              href={`/reception?selected=${session.id}`}
              className={buttonVariants({ variant: "outline", className: "border-transparent" })}
            >
              外来受付に戻る
            </Link>
          </div>
        </>
      }
    >
      <div className="flex items-center gap-3">
        <h1 className="font-heading text-[1.375rem] font-semibold">外来会計</h1>
        <Badge variant={STATUS_VARIANT[status]}>{status}</Badge>
        <div className="ml-auto w-28">
          <OptionSelect
            id="visit-kind"
            label="診察の区分"
            value={visitKind}
            options={VISIT_KINDS}
            onChange={(value) =>
              value &&
              value !== visitKind &&
              edit(() => act(CHANGE_VISIT_KIND, { accountingId, visitKind: value as typeof visitKind }))
            }
          />
        </div>
      </div>

      {(hasPending || problems.some(({ isDismissed }) => !isDismissed)) && (
        <div className="flex flex-col gap-2.5">
          <PendingOrders accounting={accounting} orders={orders} />
          <ProblemList
            problems={problems}
            hints={hints}
            inquiries={inquiries}
            canAsk={isStarted}
            choosing={{
              on,
              setting: "外来",
              onChoose: (procedureCode) =>
                act(ADD_UNIT, { accountingId, input: { items: [{ procedureCode, quantity: "1" }] } }),
            }}
          />
        </div>
      )}

      <section aria-label="算定する項目" className="flex flex-col gap-3">
        <Refusal reasons={editing.reasons} />
        <UnitTable
          units={units}
          combinations={combinations}
          onTimes={({ unit }, times) => edit(() => act(UPDATE_UNIT, { id: unit.id, input: { times } }))}
          onInsurance={({ unit }, insuranceCombinationId) =>
            edit(() => act(UPDATE_UNIT, { id: unit.id, input: { insuranceCombinationId } }))
          }
          onOpen={setOpenUnit}
          onRemove={({ items }) => edit(() => act(REMOVE_ITEMS, { ids: items.map(({ item }) => item.id) }))}
        />
        <Button variant="secondary" className="self-start" onClick={() => setDialog("セット")}>
          セットから足す
        </Button>
        <AddUnit
          on={on}
          setting="外来"
          combinations={combinations}
          onAdd={(input) => act(ADD_UNIT, { accountingId, input })}
        />
      </section>

      {revisions.length > 0 && (
        <section aria-label="変更の履歴">
          <h2 className="mb-1 text-[0.9375rem] font-bold">変更の履歴</h2>
          <RevisionList revisions={revisions} />
        </section>
      )}

      {openUnit && (
        <UnitDialog
          unit={openUnit}
          combinations={combinations}
          onClose={() => setOpenUnit(null)}
          onSave={async ({ unit, items }) => {
            if (Object.values(unit).some((value) => value !== undefined && value !== false)) {
              await act(UPDATE_UNIT, { id: openUnit.unit.id, input: unit });
            }
            for (const { calculationItemId: id, isRemoved, ...change } of items) {
              if (!isRemoved) await act(UPDATE_ITEM, { id, ...change });
            }
            const removed = items.filter(({ isRemoved }) => isRemoved).map((item) => item.calculationItemId);
            if (removed.length > 0) await act(REMOVE_ITEMS, { ids: removed });
          }}
        />
      )}
      {dialog === "セット" && (
        <AccountingSetDialog
          scope="外来"
          patientId={patientId}
          on={on}
          onAdd={async (inputs) => {
            for (const input of inputs) await act(ADD_UNIT, { accountingId, input });
          }}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === "書き換え" && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title="負担額を書き換える"
          description="システムが計算できない制度のときに使います。レセプトには影響しません。空にすると、計算した額に戻ります。"
          fields={[{ name: "amount", label: "保険診療の負担額", type: "number", unit: "円" }]}
          initial={{ amount: String(insured) }}
          onSave={({ amount }) => {
            setOverride(amount === "" || Number(amount) === calculated ? null : amount);
            setDialog(null);
          }}
        />
      )}
      <ConfirmDialog
        open={dialog === "取り込み直し"}
        onOpenChange={() => setDialog(null)}
        title="オーダーを取り込み直しますか"
        description="取り込んだ項目への変更と削除は、元に戻ります。手で足した項目は残ります。"
        action="取り込み直す"
        onConfirm={() => act(REIMPORT, { accountingId })}
      />
      <ConfirmDialog
        open={dialog === "取消"}
        onOpenChange={() => setDialog(null)}
        title="確定を取り消しますか"
        description="請求を消し、会計を「未確定」に、受付を「会計待」に戻します。"
        action="確定を取り消す"
        onConfirm={() => act(CANCEL, { accountingId })}
      />
      {isPaying && invoice && (
        <PaymentDialog
          invoiceId={invoice.id}
          sessionId={session.id}
          label={`${formatShortDate(on)} の外来`}
          onClose={() => setIsPaying(false)}
        />
      )}
    </WorkLayout>
  );
}

const formatSigned = (value: number) => `${formatYen(Math.abs(value))} ${value > 0 ? "多い" : "少ない"}額`;

function Amount({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex flex-wrap items-baseline justify-between gap-x-3">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="ml-auto font-medium">{value}</dd>
    </div>
  );
}

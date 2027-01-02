"use client";

import Link from "next/link";
import { use, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientBand } from "@/fake/screens/layout/patient-band";
import { WorkLayout } from "@/components/layout/work-layout";
import { NotFoundMessage } from "@/components/not-found-message";
import { Notice } from "@/components/notice";
import { SearchList } from "@/components/search-list";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { SAMPLE_PROCEDURES, specialCharges } from "@/fake/calculate";
import { useFakeStore } from "@/fake/store";
import type { Session, SessionAccounting, SyncConflict } from "@/fake/types";
import { OrderCard } from "@/fake/screens/orders/order-card";
import { SetDialog } from "@/fake/screens/orders/set-dialog";
import { formatDateTime } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { AccidentNotices, AccidentPayer, useAccidentChecks } from "./accident-share";
import { paidAmount } from "./amounts";
import { insuranceNames, pointsOfShares, sharesOf, totalBurden } from "./insurance-burden";
import { InvoiceDialog } from "./invoice-dialog";
import { ConflictList, ProblemList } from "./problem-list";
import { UnitTable } from "./unit-table";
import { useBilling } from "./use-billing";

const STATUS_VARIANT = { 未確定: "pending", 確定: "done", 要再確定: "problem" } as const;

/** S18 外来会計（UC-058、UC-059） */
export function OutpatientBillingScreen({ params }: { params: Promise<{ sessionId: string }> }) {
  const { sessionId } = use(params);
  const { data } = useFakeStore();
  const session = data.sessions.find((s) => s.id === sessionId);
  const accounting = data.accountings.find((a) => a.sessionId === sessionId);

  if (!session || !accounting) {
    return (
      <NotFoundMessage
        message={session ? "診察が終わると、会計を開けます。" : "この受付は見つかりません。"}
        href={session ? `/reception?selected=${session.id}` : "/reception"}
        back="外来受付に戻る"
      />
    );
  }
  return <OutpatientBilling key={session.id} session={session} accounting={accounting} />;
}

function OutpatientBilling({ session, accounting }: { session: Session; accounting: SessionAccounting }) {
  const { data } = useFakeStore();
  const billing = useBilling();
  const [openInvoiceId, setOpenInvoiceId] = useState<string | null>(null);
  const [isOverriding, setIsOverriding] = useState(false);
  const [isCancelling, setIsCancelling] = useState(false);
  const [isAddingSet, setIsAddingSet] = useState(false);

  const patient = data.patients.find((p) => p.id === session.patientId)!;
  const orders = data.orders.filter((o) => o.sessionId === session.id);
  const note = data.documents.find((d) => d.sessionId === session.id)?.content;
  const invoice = data.invoices.find((i) => i.sessionId === session.id);
  const isLocked = invoice?.settlementId !== undefined;

  const today = session.scheduledAt.slice(0, 10);
  const insurances = insuranceNames(data, patient, today);
  const shares = sharesOf(data, patient, accounting.units, today);
  const points = pointsOfShares(shares);
  const accidentChecks = useAccidentChecks(
    patient,
    today,
    accounting.units.map((unit) => unit.insurance),
  );
  const { insured: calculated, selfPay } = totalBurden(shares);
  const insured = accounting.overriddenBurden ?? calculated;
  const special = specialCharges(orders).reduce((sum, charge) => sum + charge.amount + charge.tax, 0);
  const hasConflict = accounting.conflicts.some((c) => !c.resolution);
  const hasBlocker =
    accounting.problems.some((p) => p.severity === "赤" && !p.isResolved) || accidentChecks.undecided.length > 0;
  const isFinalized = accounting.status === "確定";

  function resolveConflict(conflict: SyncConflict, resolution: NonNullable<SyncConflict["resolution"]>) {
    billing.editAccounting(
      accounting,
      {
        conflicts: accounting.conflicts.map((c) => (c.id === conflict.id ? { ...c, resolution } : c)),
        units:
          conflict.unit && resolution === "会計に取り込む"
            ? [...accounting.units, { ...conflict.unit, id: `order-${conflict.id}` }].sort((a, b) =>
                a.code.localeCompare(b.code),
              )
            : accounting.units,
      },
      "手動取り込み",
    );
  }

  return (
    <WorkLayout
      wide
      band={<PatientBand patient={patient} today={today} status={session.status} currentTab="会計" />}
      past={
        <>
          <div className="flex flex-1 flex-col gap-3 overflow-y-auto py-6 pr-7">
            <div className="flex items-baseline gap-2.5">
              <h2 className="text-[1.0625rem] font-bold">外来診療録</h2>
              <span className="font-medium">{formatDateTime(session.scheduledAt)}</span>
              <span className="ml-auto text-xs text-muted-foreground">
                {session.visitPurpose}　医師 {session.doctor}
              </span>
            </div>
            {note ? (
              <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{note}</p>
            ) : (
              <p className="text-muted-foreground">本文はありません。</p>
            )}
            {orders.map((order) => (
              <OrderCard key={order.id} order={order} on={today} />
            ))}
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
            <Amount label="合計点数" value={`${formatNumber(points)}点`} />
            {shares.length > 1 &&
              shares.map((share) => (
                <Amount
                  key={share.name}
                  label={share.name}
                  value={`${formatNumber(share.points)}点　${formatYen(share.burden)}`}
                />
              ))}
            {shares
              .filter((share) => share.accident)
              .map((share) => (
                <div key={share.name} className="rounded-lg bg-background px-3 py-2.5">
                  <AccidentPayer share={share} />
                </div>
              ))}
            <Amount
              label={shares.length > 1 ? "保険診療の自己負担" : (shares[0]?.name ?? insurances[0])}
              value={formatYen(insured)}
            />
            {special > 0 && <Amount label="特別の料金" value={formatYen(special)} />}
            <div className="border-t pt-2">
              <dt>請求額</dt>
              <dd className="text-right text-2xl font-bold">{formatYen(insured + selfPay + special)}</dd>
            </div>
          </dl>
          {accounting.overriddenBurden !== undefined && (
            <Notice tone="info">計算では {formatYen(calculated)} です。手で書き換えています。</Notice>
          )}
          <ActionGroup>
            <ActionItem disabled={isLocked} onClick={() => setIsOverriding(true)}>
              負担額を書き換える
            </ActionItem>
            {invoice && (
              <ActionItem
                disabled={isLocked || paidAmount(invoice) !== 0}
                title={paidAmount(invoice) !== 0 ? "先に領収を取り消してください" : undefined}
                onClick={() => setIsCancelling(true)}
              >
                確定を取り消す
              </ActionItem>
            )}
          </ActionGroup>
          <div className="mt-auto flex flex-col gap-2.5 pt-6">
            {(hasConflict || hasBlocker) && (
              <p className="px-1 text-xs text-problem">
                {hasConflict ? "未処理の変更があるので、確定できません。" : "赤い問題があるので、確定できません。"}
              </p>
            )}
            {isFinalized && invoice ? (
              <Button key="open" size="lg" autoFocus onClick={() => setOpenInvoiceId(invoice.id)}>
                請求と領収
              </Button>
            ) : (
              !isFinalized && (
                <Button
                  key="finalize"
                  size="lg"
                  autoFocus
                  disabled={hasConflict || hasBlocker}
                  onClick={() => setOpenInvoiceId(billing.finalize(accounting))}
                >
                  確定して請求
                </Button>
              )
            )}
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
        <Badge variant={STATUS_VARIANT[accounting.status]}>{accounting.status}</Badge>
        <span className="ml-auto text-xs text-muted-foreground">点数と薬価は見本です</span>
      </div>

      <ConflictList conflicts={accounting.conflicts} onResolve={resolveConflict} />
      <AccidentNotices
        patient={patient}
        checks={accidentChecks}
        onAssign={
          isLocked
            ? undefined
            : (name) =>
                billing.editAccounting(accounting, {
                  units: accounting.units.map((unit) => ({ ...unit, insurance: unit.insurance ?? name })),
                })
        }
      />
      <ProblemList
        problems={accounting.problems}
        onResolve={(problem) =>
          billing.editAccounting(accounting, {
            problems: accounting.problems.map((p) => (p.id === problem.id ? { ...p, isResolved: true } : p)),
          })
        }
      />

      <section aria-label="算定する項目" className="flex flex-col gap-3">
        <UnitTable
          units={accounting.units}
          insurances={insurances}
          on={today}
          onChange={isLocked ? undefined : (units) => billing.editAccounting(accounting, { units })}
        />
        {!isLocked && (
          <Button variant="secondary" className="self-start" onClick={() => setIsAddingSet(true)}>
            セットから足す
          </Button>
        )}
        {!isLocked && (
          <SearchList
            label="項目を足す"
            items={SAMPLE_PROCEDURES}
            fields={(procedure) => [procedure.name, procedure.code]}
            itemKey={(procedure) => procedure.name}
            placeholder="項目を足す。診療行為の名前で探す"
            onSelect={(procedure) =>
              billing.editAccounting(accounting, {
                units: [
                  ...accounting.units,
                  { ...procedure, id: `manual-${accounting.revisions.length + 1}`, count: 1, isAuto: false },
                ].sort((a, b) => a.code.localeCompare(b.code)),
              })
            }
          >
            {(procedure) => (
              <>
                <span className="w-8 text-xs text-muted-foreground">{procedure.code}</span>
                <span className="font-bold">{procedure.name}</span>
                <span className="ml-auto text-xs text-muted-foreground">{procedure.points}点</span>
              </>
            )}
          </SearchList>
        )}
      </section>

      {accounting.revisions.length > 0 && (
        <section aria-label="変更の履歴">
          <h2 className="mb-1 text-[0.9375rem] font-bold">変更の履歴</h2>
          <ul className="divide-y border-b">
            {accounting.revisions
              .map((revision, index) => (
                <li key={index} className="flex gap-3 py-2">
                  <span className="text-muted-foreground">{formatDateTime(revision.at)}</span>
                  <span>{revision.trigger}</span>
                  <span className="text-muted-foreground">{revision.by}</span>
                  <span className="ml-auto">
                    {revision.difference > 0 && "+"}
                    {formatNumber(revision.difference)}点
                  </span>
                </li>
              ))
              .reverse()}
          </ul>
        </section>
      )}

      <SetDialog
        open={isAddingSet}
        onOpenChange={setIsAddingSet}
        uses={["会計"]}
        today={today}
        onExpand={(set) => {
          const added = (set.procedures ?? []).map(({ name, count }, index) => ({
            ...SAMPLE_PROCEDURES.find((p) => p.name === name)!,
            id: `set-${accounting.revisions.length + 1}-${index}`,
            count,
            isAuto: false,
          }));
          billing.editAccounting(
            accounting,
            { units: [...accounting.units, ...added].sort((a, b) => a.code.localeCompare(b.code)) },
            `セット：${set.name}`,
          );
          setIsAddingSet(false);
        }}
      />
      <InvoiceDialog invoiceId={openInvoiceId} onClose={() => setOpenInvoiceId(null)} />
      <FormDialog
        open={isOverriding}
        onOpenChange={setIsOverriding}
        title="負担額を書き換える"
        description="システムが計算できない制度のときに使います。レセプトには影響しません。空にすると、計算した額に戻ります。"
        fields={[{ name: "amount", label: "保険診療の負担額", type: "number", unit: "円" }]}
        initial={{ amount: String(insured) }}
        onSave={({ amount }) => {
          billing.editAccounting(accounting, { overriddenBurden: amount === "" ? undefined : Number(amount) });
          setIsOverriding(false);
        }}
      />
      {invoice && (
        <ConfirmDialog
          open={isCancelling}
          onOpenChange={setIsCancelling}
          title="確定を取り消しますか"
          description="請求を消し、会計を「未確定」に、受付を「会計待」に戻します。"
          action="確定を取り消す"
          onConfirm={() => billing.cancelInvoice(invoice)}
        />
      )}
    </WorkLayout>
  );
}

function Amount({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex flex-wrap items-baseline justify-between gap-x-3">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="ml-auto font-medium">{value}</dd>
    </div>
  );
}

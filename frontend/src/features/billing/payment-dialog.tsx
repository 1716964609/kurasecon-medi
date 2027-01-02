"use client";

import { useId, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { Field, OptionSelect } from "@/components/form";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { InvoicePaymentsQuery, OutpatientDocumentsQueryVariables } from "@/gql/graphql";
import { addDays, addMonths, formatDateTime, toLocal } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { AccidentReceiptPrint, InpatientReceiptPrint, OutpatientPrint, SettlementReceiptPrint } from "./documents";
import { MACHINE_POLL_SECONDS, PENDING_PAYMENTS } from "./machine-payments";
import { TravelStatementButton } from "./travel-statement";
import { usePaymentMethods } from "./payment-methods";
import { SETTLEMENT_CANDIDATES, SettleDialog } from "./settlements-section";

const PAYMENTS = graphql(`
  query InvoicePayments($invoiceId: Long!) {
    invoicePayments(invoiceId: $invoiceId) {
      patient {
        id
        patientNumber
        name
      }
      invoice {
        ...InvoiceFields
        specialCharges {
          id
          kind
          amount
          taxAmount
        }
      }
      insuranceAmount
      mealAmount
      privateAmount
      allocation {
        insuranceUnpaid
        privateUnpaid
      }
      payments {
        methodName
        receiverName
        isCanceled
        payment {
          id
          amount
          paidAt
          paymentMethodId
          batchSettlementId
          canceledPaymentId
          receivedBy
        }
      }
      pastUnpaid
      pastOverpaid
      defaultPaymentMethodId
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterPayment($invoiceId: Long!, $input: PaymentInput!) {
    registerPayment(invoiceId: $invoiceId, input: $input) {
      pastUnpaid
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdatePayment($id: Long!, $input: PaymentInput!) {
    updatePayment(paymentId: $id, input: $input) {
      pastUnpaid
    }
  }
`);

const CANCEL = graphql(`
  mutation CancelPayment($id: Long!) {
    cancelPayment(paymentId: $id) {
      pastUnpaid
    }
  }
`);

const DELETE = graphql(`
  mutation DeletePayment($id: Long!) {
    deletePayment(paymentId: $id) {
      pastUnpaid
    }
  }
`);

const DISCOUNT = graphql(`
  mutation SetInvoiceDiscount($invoiceId: Long!, $amount: Decimal!) {
    setInvoiceDiscount(invoiceId: $invoiceId, amount: $amount) {
      pastUnpaid
    }
  }
`);

const SEND_TO_MACHINE = graphql(`
  mutation SendToPaymentMachine($invoiceId: Long!) {
    sendToPaymentMachine(invoiceId: $invoiceId) {
      pastUnpaid
    }
  }
`);

/** シミュレーター：患者が、送られた額をすべて支払う（C-003） */
const PAY_AT_MACHINE = graphql(`
  mutation PayAtSimulatedMachine($invoiceId: Long!) {
    payAtSimulatedMachine(invoiceId: $invoiceId)
  }
`);

const RECEIVE_FROM_MACHINE = graphql(`
  mutation ReceivePaymentMachineResult($invoiceId: Long!) {
    receivePaymentMachineResult(invoiceId: $invoiceId) {
      pastUnpaid
    }
  }
`);

const EXCLUDE = graphql(`
  mutation SetInvoiceExcluded($invoiceId: Long!, $isExcluded: Boolean!) {
    setInvoiceExcludedFromCollection(invoiceId: $invoiceId, isExcluded: $isExcluded) {
      pastUnpaid
    }
  }
`);

type Screen = InvoicePaymentsQuery["invoicePayments"];
type PaymentRow = Screen["payments"][number];
type Kinds = NonNullable<OutpatientDocumentsQueryVariables["kinds"]>;

const KINDS = ["領収書", "明細書", "処方箋", "薬剤情報", "お薬手帳のシール"] as const satisfies Kinds;

export type Paying = {
  invoiceId: number;
  /** 何の請求か。例：2027年3月分の入院 */
  label: string;
  /** 外来の請求のときに渡す。帳票に使う */
  sessionId?: number;
};

/** D12 請求と領収（UC-060、UC-061、UC-067） */
export function PaymentDialog({ invoiceId, label, sessionId, onClose }: Paying & { onClose: () => void }) {
  const query = useData(PAYMENTS, { invoiceId });
  const screen = query.data?.invoicePayments;
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>請求と領収</DialogTitle>
          <DialogDescription>
            <span className="mr-3 font-bold text-foreground">{screen?.patient.name}</span>
            {screen?.patient.patientNumber}　{label}
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ invoicePayments }) => <PaymentBody screen={invoicePayments} sessionId={sessionId} onClose={onClose} />}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}

function PaymentBody({ screen, sessionId, onClose }: { screen: Screen; sessionId?: number; onClose: () => void }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [printing, setPrinting] = useState<{ kinds?: Kinds } | null>(null);
  const { invoice: view, payments } = screen;
  const { id: invoiceId, status, excludedFromCollection, discountAmount } = view.invoice;
  const balance = Number(view.balance);
  const isSettled = payments.some(({ payment, isCanceled }) => payment.batchSettlementId !== null && !isCanceled);
  const isConfirmed = status === "確定済";
  const isAccident = view.invoice.accidentStatementId !== null;
  const isInpatient = view.invoice.costCalendarId !== null;
  const Receipt = isAccident ? AccidentReceiptPrint : isInpatient ? InpatientReceiptPrint : undefined;
  const isPaid = balance === 0 && payments.length > 0;
  const exclude = (isExcluded: boolean) => submit(() => act(EXCLUDE, { invoiceId, isExcluded }));

  return (
    <>
      <div className="grid min-h-0 grid-cols-2 gap-6 overflow-y-auto">
        <section aria-label="請求" className="flex flex-col gap-3">
          <dl className="flex flex-col divide-y rounded-lg bg-muted px-4 py-1">
            {isAccident ? (
              <>
                {Number(screen.insuranceAmount) > 0 && (
                  <Row label="保険会社の入金で足りない分" value={screen.insuranceAmount} />
                )}
                {Number(screen.privateAmount) > 0 && <Row label="文書料" value={screen.privateAmount} />}
              </>
            ) : (
              <>
                <Row label="診療費の負担" value={screen.insuranceAmount} />
                {isInpatient && <Row label="食事の標準負担額" value={screen.mealAmount} />}
                <Row label="保険外" value={screen.privateAmount} />
              </>
            )}
            {view.specialCharges.map((charge) => (
              <Row
                key={charge.id}
                label={`特別の料金　${charge.kind}`}
                value={String(Number(charge.amount) + Number(charge.taxAmount))}
              />
            ))}
            {Number(discountAmount) > 0 && <Row label="割引（税込）" value={`-${discountAmount}`} />}
            <Row label="合計" value={view.amount} strong />
            {Number(view.insurerPaidAmount) > 0 && (
              <Row label="保険会社が払った分" value={`-${view.insurerPaidAmount}`} />
            )}
          </dl>
          <OtherUnpaid amount={screen.pastUnpaid} patientId={screen.patient.id} sessionId={sessionId} />
          {Number(screen.pastOverpaid) > 0 && (
            <Notice tone="pending">ほかの請求に、過入金が {yen(screen.pastOverpaid)} あります。</Notice>
          )}
          {sessionId !== undefined && isConfirmed && (
            <div className="flex flex-wrap gap-2">
              <Button
                // 領収し終えたら、印刷のボタンに移す。Enter だけで印刷まで進める（NFR-029）
                key={String(isPaid)}
                size="sm"
                autoFocus={isPaid}
                onClick={() => setPrinting({})}
              >
                書類をまとめて印刷
              </Button>
              {KINDS.map((kind) => (
                <Button key={kind} variant="secondary" size="sm" onClick={() => setPrinting({ kinds: [kind] })}>
                  {kind}
                </Button>
              ))}
              {isPaid && <TravelStatementButton patientId={screen.patient.id} sessionId={sessionId} />}
            </div>
          )}
        </section>

        <section aria-label="領収" className="flex flex-col gap-3">
          <PaymentHistory
            payments={payments}
            isLocked={isSettled}
            isInpatient={isInpatient}
            // 外来の領収書は、ほかの帳票とまとめて左で印刷する
            Receipt={isConfirmed ? Receipt : undefined}
          />
          <p className="flex items-baseline justify-between px-1">
            <span>{balance < 0 ? "過入金" : "未収"}</span>
            <strong className={cn("text-lg", balance !== 0 && "text-problem")}>{formatYen(Math.abs(balance))}</strong>
          </p>
          <Refusal reasons={reasons} />
          {isSettled ? (
            <Notice tone="info">一括精算に入っているので変えられません。患者の会計で精算を取り消してください。</Notice>
          ) : excludedFromCollection ? (
            <Notice tone="info" action="回収の対象に戻す" onAction={() => exclude(false)}>
              これ以上の回収と返金をしない請求です。
            </Notice>
          ) : !isConfirmed ? (
            <Notice tone="pending">
              {status === "請求後変更"
                ? "請求した後に会計が変わっています。確定し直すまで、領収できません。"
                : "請求を確定すると、領収できます。"}
            </Notice>
          ) : (
            (balance > 0 || payments.length === 0) && (
              <PaymentForm key={`${payments.length}-${view.balance}`} screen={screen} />
            )
          )}
        </section>
      </div>

      <DialogFooter>
        {!isSettled && !excludedFromCollection && balance !== 0 && (
          <Button variant="ghost" className="mr-auto" disabled={isSending} onClick={() => exclude(true)}>
            回収対象外にする
          </Button>
        )}
        <Button variant="secondary" onClick={onClose}>
          閉じる
        </Button>
      </DialogFooter>
      {printing && sessionId !== undefined && (
        <OutpatientPrint sessionId={sessionId} kinds={printing.kinds} onClose={() => setPrinting(null)} />
      )}
    </>
  );
}

/** ほかの請求の未収。外来どうしなら、この請求と合わせて一度に領収できる（UC-062） */
function OtherUnpaid({ amount, patientId, sessionId }: { amount: string; patientId: number; sessionId?: number }) {
  const today = useNow()?.slice(0, 10) ?? "";
  const [isSettling, setIsSettling] = useState(false);
  const [printingId, setPrintingId] = useState<number | null>(null);
  // 一度に精算できるのは 1 年分まで
  const period = { from: today && addDays(addMonths(today, -12), 1), to: today };
  const { data } = useData(
    SETTLEMENT_CANDIDATES,
    { patientId, ...period },
    { enabled: today !== "" && sessionId !== undefined && Number(amount) > 0 },
  );
  const { lines = [], totalAmount = "0" } = data?.settlementCandidates ?? {};
  const canSettle = lines.length > 1 && lines.some((line) => line.sessionId === sessionId);

  return (
    <>
      {Number(amount) > 0 && (
        <Notice
          tone="pending"
          action={canSettle ? `合わせて ${yen(totalAmount)} を領収` : undefined}
          onAction={() => setIsSettling(true)}
        >
          ほかの請求に、未収が {yen(amount)} あります。
        </Notice>
      )}
      {isSettling && (
        <SettleDialog
          patientId={patientId}
          today={today}
          from={lines[0]?.visitedOn}
          onClose={() => setIsSettling(false)}
          onSettled={(id) => {
            setIsSettling(false);
            setPrintingId(id);
          }}
        />
      )}
      {printingId !== null && <SettlementReceiptPrint id={printingId} onClose={() => setPrintingId(null)} />}
    </>
  );
}

const yen = (value: string) => formatYen(Number(value));

function Row({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <div className="flex items-baseline justify-between py-2">
      <dt className={strong ? "font-bold" : undefined}>{label}</dt>
      <dd className={strong ? "text-xl font-bold" : undefined}>{yen(value)}</dd>
    </div>
  );
}

function PaymentHistory({
  payments,
  isLocked,
  isInpatient,
  Receipt,
}: {
  payments: PaymentRow[];
  isLocked: boolean;
  isInpatient: boolean;
  /** 領収ごとの領収書。出さないときは空 */
  Receipt?: React.ComponentType<{ paymentId: number; onClose: () => void }>;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const methods = usePaymentMethods();
  const [target, setTarget] = useState<{ kind: "直す" | "削除" | "印刷"; row: PaymentRow } | null>(null);
  const close = () => setTarget(null);

  const button = (label: string, onClick: () => void) => (
    <Button variant="ghost" size="xs" className="text-muted-foreground" disabled={isSending} onClick={onClick}>
      {label}
    </Button>
  );

  return (
    <div className="rounded-lg bg-muted px-4 py-1">
      {payments.length === 0 && <p className="py-2 text-muted-foreground">領収はまだありません。</p>}
      <ul className="divide-y">
        {payments.map((row) => {
          const { payment, methodName, receiverName, isCanceled } = row;
          const amount = Number(payment.amount);
          const isOpen = !isLocked && !isCanceled && payment.canceledPaymentId === null;
          return (
            <li key={payment.id} className="py-2">
              <p className="flex items-center gap-2">
                <Badge variant="secondary">{methodName ?? (payment.receivedBy === null ? "自動精算機" : "0円")}</Badge>
                <span className="text-xs text-muted-foreground">{payment.canceledPaymentId !== null && "取消"}</span>
                <span className={cn("ml-auto font-medium", isCanceled && "line-through")}>{formatYen(amount)}</span>
              </p>
              <p className="flex flex-wrap items-center text-xs text-muted-foreground">
                {formatDateTime(toLocal(payment.paidAt))}　{receiverName}
                <span className="ml-auto">
                  {Receipt && !isCanceled && amount >= 0 && button("領収書", () => setTarget({ kind: "印刷", row }))}
                  {isOpen && payment.receivedBy !== null && button("直す", () => setTarget({ kind: "直す", row }))}
                  {isOpen && amount > 0 && button("取り消す", () => submit(() => act(CANCEL, { id: payment.id })))}
                  {!isLocked && !isCanceled && button("削除", () => setTarget({ kind: "削除", row }))}
                </span>
              </p>
            </li>
          );
        })}
      </ul>
      <Refusal reasons={reasons} />
      {target?.kind === "直す" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="領収を直す"
          description="登録を間違えたときだけ使います。"
          fields={[
            { name: "amount", label: "領収金額", type: "number", unit: "円", required: true, width: "half" },
            {
              name: "method",
              label: "支払方法",
              type: "select",
              options: methods,
              width: "half",
              // 入院では、削除してから登録し直す（BR-195）
              disabled: isInpatient,
              when: ({ amount }) => Number(amount) > 0,
            },
          ]}
          initial={{
            amount: String(Number(target.row.payment.amount)),
            method: String(target.row.payment.paymentMethodId ?? ""),
          }}
          onSave={async ({ amount, method }) => {
            const paymentMethodId = Number(amount) > 0 && method ? Number(method) : null;
            await act(UPDATE, { id: target.row.payment.id, input: { amount, paymentMethodId } });
            close();
          }}
        />
      )}
      <ConfirmDialog
        open={target?.kind === "削除"}
        onOpenChange={(open) => !open && close()}
        title="領収を削除しますか"
        description="登録を間違えたときだけ使います。元に戻せず、記録も残りません。返金したときは「取り消す」を使ってください。"
        action="削除する"
        onConfirm={() => act(DELETE, { id: target!.row.payment.id })}
      />
      {target?.kind === "印刷" && Receipt && <Receipt paymentId={target.row.payment.id} onClose={close} />}
    </div>
  );
}

function PaymentForm({
  screen: { invoice: view, defaultPaymentMethodId, payments, privateAmount },
}: {
  screen: Screen;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const methods = usePaymentMethods();
  const id = useId();
  const { id: invoiceId, discountAmount } = view.invoice;
  const balance = Number(view.balance);
  const [amount, setAmount] = useState(String(balance));
  const [discount, setDiscount] = useState(String(Number(discountAmount)));
  const [chosen, setChosen] = useState<string | null>(null);
  const sent = useData(PENDING_PAYMENTS, {}, { pollSeconds: MACHINE_POLL_SECONDS }).data?.pendingMachinePayments.find(
    ({ invoice }) => invoice.invoice.id === invoiceId,
  );
  const isPaidAtMachine = sent !== undefined && sent.paidAmount !== null;
  const method = chosen ?? (defaultPaymentMethodId === null ? null : String(defaultPaymentMethodId));

  function save(event: React.FormEvent) {
    event.preventDefault();
    if (amount === "") return;
    const paymentMethodId = Number(amount) > 0 && method ? Number(method) : null;
    submit(() => act(REGISTER, { invoiceId, input: { amount, paymentMethodId } }));
  }

  return (
    <form onSubmit={save} className="flex flex-col gap-3">
      <div className="grid grid-cols-2 gap-3">
        <Field id={`${id}-amount`} label="領収金額">
          <Input
            id={`${id}-amount`}
            type="number"
            min={0}
            autoFocus
            value={amount}
            onChange={(event) => setAmount(event.target.value)}
          />
        </Field>
        <Field id={`${id}-method`} label="支払方法">
          <OptionSelect id={`${id}-method`} value={method} options={methods} onChange={setChosen} />
        </Field>
      </div>
      {Number(amount) > balance && <Notice tone="pending">請求より多い分は、過入金として残ります。</Notice>}
      {amount !== "" && Number(amount) === 0 && balance > 0 && (
        <Notice tone="pending">0 円で登録すると、全額が未収のままになります。</Notice>
      )}
      <Refusal reasons={reasons} />
      <Button type="submit" size="lg" disabled={amount === "" || isSending}>
        領収を登録
      </Button>
      {balance > 0 &&
        (sent ? (
          <Notice
            tone="info"
            action="支払いの結果を受け取る"
            onAction={() => submit(() => act(RECEIVE_FROM_MACHINE, { invoiceId }))}
          >
            自動精算機に {yen(sent.sentAmount)} を送りました。
            {isPaidAtMachine ? "患者が支払いました。" : "患者が支払ったら、"}結果を受け取ってください。
            {!isPaidAtMachine && (
              <Button
                type="button"
                variant="secondary"
                size="xs"
                className="mt-2 block"
                onClick={() => submit(() => act(PAY_AT_MACHINE, { invoiceId }, [PENDING_PAYMENTS]))}
              >
                検証用：患者が全額を支払う
              </Button>
            )}
          </Notice>
        ) : (
          <Button
            type="button"
            variant="secondary"
            disabled={isSending}
            onClick={() => submit(() => act(SEND_TO_MACHINE, { invoiceId }))}
          >
            自動精算機に送る
          </Button>
        ))}
      {/* 割引できるのは、保険外の費用まで。領収の前だけ（UC-061 の A4） */}
      {payments.length === 0 && Number(privateAmount) > 0 && (
        <div className="flex items-end gap-2">
          <Field id={`${id}-discount`} label="割引（税込）" className="flex-1">
            <Input
              id={`${id}-discount`}
              type="number"
              min={0}
              value={discount}
              onChange={(event) => setDiscount(event.target.value)}
            />
          </Field>
          <Button
            type="button"
            variant="secondary"
            disabled={isSending || discount === "" || Number(discount) === Number(discountAmount)}
            onClick={() => submit(() => act(DISCOUNT, { invoiceId, amount: discount }))}
          >
            割引を入れる
          </Button>
        </div>
      )}
    </form>
  );
}

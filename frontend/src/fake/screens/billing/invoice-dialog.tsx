"use client";

import { useId, useState } from "react";
import { Field, OptionSelect } from "@/components/form";
import { Notice } from "@/components/notice";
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
import { useFakeStore } from "@/fake/store";
import type { Invoice } from "@/fake/types";
import { linesOfCalendar } from "@/fake/screens/inpatient-billing/totals";
import { formatDateTime } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { balanceOf, insuredLabel, invoiceTotal, paidAmount } from "./amounts";
import { AccidentPayer } from "./accident-share";
import { sharesOf } from "./insurance-burden";
import { dispensedOf, InvoicePrintDialog, type InvoicePrint } from "./invoice-prints";
import { useBilling } from "./use-billing";

const PRINTS: InvoicePrint[] = ["請求書", "領収書", "明細書", "薬剤情報", "お薬手帳シール"];

/** D12 請求と領収（UC-060、UC-061、UC-067） */
export function InvoiceDialog({ invoiceId, onClose }: { invoiceId: string | null; onClose: () => void }) {
  const invoice = useFakeStore().data.invoices.find((i) => i.id === invoiceId);

  return (
    <Dialog open={invoice !== undefined} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        {invoice && <InvoiceBody key={invoice.id} invoice={invoice} onClose={onClose} />}
      </DialogContent>
    </Dialog>
  );
}

function InvoiceBody({ invoice, onClose }: { invoice: Invoice; onClose: () => void }) {
  const { data } = useFakeStore();
  const billing = useBilling();
  const [printing, setPrinting] = useState<InvoicePrint | null>(null);

  const patient = data.patients.find((p) => p.id === invoice.patientId)!;
  const balance = balanceOf(invoice);
  const otherUnpaid = data.invoices
    .filter((i) => i.patientId === invoice.patientId && i.id !== invoice.id && !i.isClosed)
    .reduce((sum, i) => sum + Math.max(0, balanceOf(i)), 0);
  const isLocked = invoice.settlementId !== undefined;
  const hasDispensed = dispensedOf(data, invoice).length > 0;
  // 薬の説明は、院内で渡した薬があるときだけ出す
  const prints = PRINTS.filter((kind) => hasDispensed || (kind !== "薬剤情報" && kind !== "お薬手帳シール"));

  return (
    <>
      <DialogHeader>
        <DialogTitle>請求と領収</DialogTitle>
        <DialogDescription>
          <span className="mr-3 font-bold text-foreground">{patient.name}</span>
          {patient.patientNumber}　{invoice.scope}　{invoice.label}
        </DialogDescription>
      </DialogHeader>

      <div className="grid min-h-0 grid-cols-2 gap-6 overflow-y-auto">
        <section aria-label="請求" className="flex flex-col gap-3">
          <dl className="flex flex-col divide-y rounded-lg bg-muted px-4 py-1">
            <Row label={insuredLabel(data, [invoice])} value={formatYen(invoice.insuredAmount)} />
            {invoice.mealAmount > 0 && <Row label="食事の標準負担額" value={formatYen(invoice.mealAmount)} />}
            <Row label="保険外" value={formatYen(invoice.uninsuredAmount)} />
            {invoice.specialCharges.map((charge, index) => (
              <Row key={index} label={`特別の料金　${charge.kind}`} value={formatYen(charge.amount + charge.tax)} />
            ))}
            {invoice.discount > 0 && <Row label="割引（税込）" value={`−${formatYen(invoice.discount)}`} />}
            <Row label="合計" value={formatYen(invoiceTotal(invoice))} strong />
          </dl>
          {otherUnpaid > 0 && <Notice tone="pending">過去の未収が {formatYen(otherUnpaid)} あります。</Notice>}
          <PointTable invoice={invoice} />
          <div className="flex flex-wrap gap-2">
            {prints.map((kind) => (
              <Button
                // 領収し終えたら、領収書のボタンに移す。Enter だけで印刷まで進める（NFR-029）
                key={`${kind}-${balance === 0}`}
                variant="secondary"
                size="sm"
                autoFocus={kind === "領収書" && balance === 0}
                disabled={kind === "領収書" && invoice.payments.length === 0}
                onClick={() => setPrinting(kind)}
              >
                {kind}を印刷
              </Button>
            ))}
          </div>
        </section>

        <section aria-label="領収" className="flex flex-col gap-3">
          <PaymentHistory invoice={invoice} isLocked={isLocked} />
          <p className="flex items-baseline justify-between px-1">
            <span>{balance < 0 ? "過入金" : "未収"}</span>
            <strong className={balance === 0 ? "text-lg" : "text-lg text-problem"}>
              {formatYen(Math.abs(balance))}
            </strong>
          </p>
          {isLocked ? (
            <Notice tone="info">一括精算に入っているので変えられません。患者の会計で精算を取り消してください。</Notice>
          ) : invoice.isClosed ? (
            <Notice
              tone="info"
              action="回収の対象に戻す"
              onAction={() => billing.changeInvoice(invoice.id, (i) => ({ ...i, isClosed: false }))}
            >
              これ以上の回収と返金をしない請求です。
            </Notice>
          ) : (
            balance > 0 && <PaymentForm key={`${invoice.payments.length}-${invoice.discount}`} invoice={invoice} />
          )}
        </section>
      </div>

      <DialogFooter>
        {!isLocked && !invoice.isClosed && balance !== 0 && (
          <Button
            variant="ghost"
            className="mr-auto"
            onClick={() => billing.changeInvoice(invoice.id, (i) => ({ ...i, isClosed: true }))}
          >
            回収対象外にする
          </Button>
        )}
        <Button variant="secondary" onClick={onClose}>
          閉じる
        </Button>
      </DialogFooter>
      <InvoicePrintDialog kind={printing} invoices={[invoice]} onClose={() => setPrinting(null)} />
    </>
  );
}

/** 保険別、区分別の点数（UC-059 の手順 2） */
function PointTable({ invoice }: { invoice: Invoice }) {
  const { data } = useFakeStore();
  const patient = data.patients.find((p) => p.id === invoice.patientId)!;
  const units = data.accountings.find((a) => a.sessionId === invoice.sessionId)?.units;
  const calendar = data.costCalendars.find((c) => c.id === invoice.costCalendarId);
  const stay = data.hospitalizations.find((h) => h.id === calendar?.hospitalizationId);
  const session = data.sessions.find((s) => s.id === invoice.sessionId);
  const lines = invoice.sessionId ? units : calendar && linesOfCalendar(calendar, stay?.admittedOn ?? "");
  const on = session?.scheduledAt.slice(0, 10) ?? calendar?.syncedUntil ?? invoice.billedOn;
  const shares = lines ? sharesOf(data, patient, lines, on) : [];
  if (shares.length === 0) return null;
  return (
    <section aria-label="保険別の点数" className="flex flex-col gap-2.5 rounded-lg bg-muted px-4 py-3">
      {shares.map((share) => (
        <div key={share.name}>
          <h3 className="flex justify-between font-bold">
            {share.name}
            <span>{formatNumber(share.points)}点</span>
          </h3>
          <dl className="mt-1 grid grid-cols-2 gap-x-5 text-[0.8125rem]">
            {share.accident && (
              <div className="col-span-2">
                <AccidentPayer share={share} />
              </div>
            )}
            {share.sections.map(([label, points]) => (
              <div key={label} className="flex justify-between">
                <dt className="text-muted-foreground">{label}</dt>
                <dd>{formatNumber(points)}</dd>
              </div>
            ))}
          </dl>
        </div>
      ))}
      {invoice.status === "請求後変更" && (
        <p className="text-xs text-problem">会計を変えたので、確定し直すまで、請求額とは合いません。</p>
      )}
    </section>
  );
}

function Row({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <div className="flex items-baseline justify-between py-2">
      <dt className={strong ? "font-bold" : undefined}>{label}</dt>
      <dd className={strong ? "text-xl font-bold" : undefined}>{value}</dd>
    </div>
  );
}

function PaymentHistory({ invoice, isLocked }: { invoice: Invoice; isLocked: boolean }) {
  const { cancelPayment } = useBilling();

  return (
    <div className="rounded-lg bg-muted px-4 py-1">
      {invoice.payments.length === 0 && <p className="py-2 text-muted-foreground">領収はまだありません。</p>}
      <ul className="divide-y">
        {invoice.payments.map((payment) => (
          <li key={payment.id} className="flex items-center gap-2 py-2">
            <span className="text-xs whitespace-nowrap text-muted-foreground">{formatDateTime(payment.paidAt)}</span>
            <Badge variant="secondary">{payment.method}</Badge>
            <span className="ml-auto font-medium whitespace-nowrap">{formatYen(payment.amount)}</span>
            {!isLocked && payment.amount > 0 && !payment.isCancelled && (
              <Button
                variant="ghost"
                size="xs"
                className="text-muted-foreground"
                onClick={() => cancelPayment(invoice, payment)}
              >
                {invoice.scope === "外来" ? "取り消す" : "削除"}
              </Button>
            )}
          </li>
        ))}
      </ul>
      {invoice.payments.length > 1 && (
        <p className="border-t py-2 text-right font-bold">{formatYen(paidAmount(invoice))}</p>
      )}
    </div>
  );
}

function PaymentForm({ invoice }: { invoice: Invoice }) {
  const { data } = useFakeStore();
  const { addPayment, changeInvoice } = useBilling();
  const id = useId();
  const balance = balanceOf(invoice);
  const [amount, setAmount] = useState(String(balance));
  const [discount, setDiscount] = useState(String(invoice.discount));
  const [method, setMethod] = useState(data.paymentMethods[invoice.scope === "外来" ? 0 : 2] ?? data.paymentMethods[0]);
  const [machineError, setMachineError] = useState(false);

  function save(event: React.FormEvent) {
    event.preventDefault();
    if (Number(amount) > 0) addPayment(invoice, Number(amount), method);
  }

  /** 結果はシミュレーター（S38）で選ぶ */
  function sendToMachine() {
    if (data.simulators.自動精算機 === "成功") addPayment(invoice, balance, "自動精算機");
    else setMachineError(true);
  }

  return (
    <form onSubmit={save} className="flex flex-col gap-3">
      <div className="grid grid-cols-2 gap-3">
        <Field id={`${id}-amount`} label="領収金額">
          <Input
            id={`${id}-amount`}
            type="number"
            min={1}
            autoFocus
            value={amount}
            onChange={(event) => setAmount(event.target.value)}
          />
        </Field>
        <Field id={`${id}-method`} label="支払方法">
          <OptionSelect
            id={`${id}-method`}
            value={method}
            options={data.paymentMethods}
            onChange={(value) => value && setMethod(value)}
          />
        </Field>
      </div>
      {Number(amount) > balance && <Notice tone="pending">請求より多い分は、過入金として残ります。</Notice>}
      {machineError && (
        <Notice tone="problem">自動精算機から支払いの結果が返りませんでした。窓口で受け取ってください。</Notice>
      )}
      <Button type="submit" size="lg" disabled={!(Number(amount) > 0)}>
        領収を登録
      </Button>
      <Button type="button" variant="secondary" onClick={sendToMachine}>
        自動精算機に送る
      </Button>
      {invoice.payments.length === 0 && (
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
            disabled={Number(discount) === invoice.discount || Number(discount) > balance + invoice.discount}
            onClick={() => changeInvoice(invoice.id, (i) => ({ ...i, discount: Number(discount) }))}
          >
            割引を入れる
          </Button>
        </div>
      )}
    </form>
  );
}

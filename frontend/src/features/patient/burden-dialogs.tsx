"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import { formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import type { CoverageRecords } from "./coverage";

const CHANGE_BURDEN_RATE = graphql(`
  mutation ChangeBurdenRate($id: Long!, $burdenRate: Int!, $effectiveFrom: Date!) {
    changeBurdenRate(id: $id, burdenRate: $burdenRate, effectiveFrom: $effectiveFrom) {
      warnings
    }
  }
`);
const RECORD_PAYMENT = graphql(`
  mutation RecordOtherPayment($patientSubsidyId: Long!, $amount: Decimal!, $paidOn: Date!) {
    recordOtherInstitutionPayment(patientSubsidyId: $patientSubsidyId, amount: $amount, paidOn: $paidOn) {
      id
    }
  }
`);
const REMOVE_PAYMENT = graphql(`
  mutation RemoveOtherPayment($id: Long!) {
    removeOtherInstitutionPayment(id: $id)
  }
`);

/** 負担割合を、ある日から変える（BR-037） */
export function BurdenRateDialog({
  insurance,
  today,
  onClose,
}: {
  insurance: CoverageRecords["医療保険"];
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="負担割合を変える"
      description="適用日より前の会計は、今の割合のままです。"
      fields={[
        {
          name: "burdenRate",
          label: "負担割合（割）",
          type: "select",
          options: ["0", "1", "2", "3", "10"],
          required: true,
          width: "half",
        },
        { name: "effectiveFrom", label: "適用日", type: "date", required: true, width: "half" },
      ]}
      initial={{ effectiveFrom: today }}
      onSave={async ({ burdenRate, effectiveFrom }) => {
        await act(CHANGE_BURDEN_RATE, { id: insurance.id, burdenRate: Number(burdenRate), effectiveFrom });
        onClose();
      }}
    />
  );
}

/** ほかの医療機関で支払った、公費の自己負担額（UC-020 の A2） */
export function OtherPaymentDialog({
  record,
  today,
  onClose,
}: {
  record: CoverageRecords["公費"];
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, error, submit } = useSubmit();
  const [payments, setPayments] = useState(record.otherInstitutionPayments);
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="ほかの医療機関での支払い"
      description="当月の上限額に算入します。"
      fields={[
        { name: "paidOn", label: "支払った日", type: "date", required: true, width: "half" },
        { name: "amount", label: "支払済みの額", type: "number", unit: "円", required: true, width: "half" },
      ]}
      initial={{ paidOn: today }}
      note={() => (
        <div className="flex flex-col gap-2">
          {payments.map((payment) => (
            <p key={payment.id} className="flex items-center justify-between rounded-lg bg-muted px-3.5 py-1.5">
              {formatShortDate(payment.paidOn)}　{formatYen(Number(payment.amount))}
              <Button
                variant="ghost"
                size="xs"
                disabled={isSending}
                onClick={() =>
                  submit(async () => {
                    await act(REMOVE_PAYMENT, { id: payment.id });
                    setPayments(payments.filter(({ id }) => id !== payment.id));
                  })
                }
              >
                消す
              </Button>
            </p>
          ))}
          {error && <Notice tone="problem">{error}</Notice>}
        </div>
      )}
      onSave={async ({ paidOn, amount }) => {
        await act(RECORD_PAYMENT, { patientSubsidyId: record.patientSubsidy.id, amount, paidOn });
        onClose();
      }}
    />
  );
}

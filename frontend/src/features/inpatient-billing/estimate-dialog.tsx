"use client";

import { CLOSE, FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import { formatMonth } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useData } from "@/lib/query";

const ESTIMATE = graphql(`
  query EstimateInpatientCharges($hospitalizationId: Long!, $through: Date!) {
    estimateInpatientCharges(hospitalizationId: $hospitalizationId, through: $through) {
      totalAmount
      months {
        yearMonth
        points
        amount
        problems
      }
    }
  }
`);

/** 退院日までの概算。請求は作らない（UC-066 の A4） */
export function EstimateDialog({
  hospitalizationId,
  patientName,
  through,
  onClose,
}: {
  hospitalizationId: number;
  patientName: string;
  through: string;
  onClose: () => void;
}) {
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="退院日までの概算"
      description={`${patientName}　請求は作りません。注射、検査、リハビリのように、行ってから計上する費用は、まだの分を含みません。`}
      fields={[{ name: "through", label: "この日まで", type: "date", required: true }]}
      initial={{ through }}
      note={(values) => values.through && <Estimate hospitalizationId={hospitalizationId} through={values.through} />}
      action={CLOSE}
      onSave={onClose}
    />
  );
}

function Estimate(variables: { hospitalizationId: number; through: string }) {
  const query = useData(ESTIMATE, variables);
  return (
    <Loaded query={query}>
      {({ estimateInpatientCharges: { months, totalAmount } }) => (
        <div className="flex flex-col gap-3">
          <dl className="divide-y rounded-lg bg-muted px-4 py-1">
            {months.map(({ yearMonth, points, amount }) => (
              <div key={yearMonth} className="flex items-baseline gap-3 py-2">
                <dt>{formatMonth(yearMonth)}</dt>
                <dd className="ml-auto text-xs text-muted-foreground">{formatNumber(points)}点</dd>
                <dd className="font-medium">{formatYen(Number(amount))}</dd>
              </div>
            ))}
            <div className="flex items-baseline justify-between py-2 font-bold">
              <dt>合計</dt>
              <dd className="text-xl">{formatYen(Number(totalAmount))}</dd>
            </div>
          </dl>
          {[...new Set(months.flatMap(({ problems }) => problems))].map((problem) => (
            <Notice key={problem} tone="pending">
              {problem}
            </Notice>
          ))}
        </div>
      )}
    </Loaded>
  );
}

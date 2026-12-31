"use client";

import { FormDialog } from "@/components/form-dialog";
import { Input } from "@/components/ui/input";
import { HandlingNote } from "@/features/accidents/payment-dialogs";
import {
  OVERPAID_HANDLINGS,
  SHORTFALL_HANDLINGS,
  type ShortfallHandling,
  type Statement,
} from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { isWaiting, paidOf } from "./statements";
import { useAccidents } from "./use-accidents";

const restOf = (data: FakeData, statement: Statement) => statement.billedAmount - paidOf(data, statement.id);
const insurerIdOf = (data: FakeData, statement: Statement) =>
  data.accidentInsurers.find((i) => i.id === statement.accidentInsurerId)?.insurerId;
/** 割り当て。入力欄の値は文字だけなので、JSON にして持つ */
type Allocations = { insurerId: string; amounts: Record<string, string> };
const parse = (value: string): Allocations => JSON.parse(value);
const toValue = (allocations: Allocations) => JSON.stringify(allocations);

/** D33 保険会社からの入金（UC-085 の手順 3、A1） */
export function PaymentDialog({ statement, onClose }: { statement?: Statement; onClose: () => void }) {
  const { data } = useFakeStore();
  const { today, addPayment } = useAccidents();
  const waiting = data.statements.filter((s) => isWaiting(s) && s.billedAmount > 0);
  const openFor = (insurerId: string | undefined) => waiting.filter((s) => insurerIdOf(data, s) === insurerId);
  const insurers = data.autoInsurers.filter((i) => openFor(i.id).length > 0);
  const labelOf = (s: Statement) => {
    const accident = data.accidents.find((a) => a.id === s.accidentId);
    const patient = data.patients.find((p) => p.id === accident?.patientId);
    return `${patient?.name}　${formatMonth(s.periodStart)}　${s.scope}`;
  };

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="保険会社からの入金"
      description="1 回の振込に何人分も入っているときは、明細書ごとに額を分けます。患者の領収には入りません。"
      fields={[
        {
          name: "insurerId",
          label: "保険会社",
          type: "select",
          options: insurers.map((i) => ({ value: i.id, label: i.name })),
          required: true,
          width: "half",
        },
        { name: "paidOn", label: "入金日", type: "date", required: true, width: "half" },
        { name: "amount", label: "振込の額", type: "number", unit: "円", required: true, width: "half" },
        { name: "transferName", label: "振込の名義", width: "half" },
        {
          name: "allocations",
          label: "明細書への割り当て",
          type: "custom",
          when: (v) => !!v.insurerId,
          render: ({ id, value, onChange }) => (
            <AllocationList
              id={id}
              statements={waiting}
              insurerIdOf={(s) => insurerIdOf(data, s)}
              labelOf={labelOf}
              restOf={(s) => restOf(data, s)}
              value={value}
              onChange={onChange}
            />
          ),
        },
      ]}
      initial={{
        paidOn: today,
        insurerId: (statement && insurerIdOf(data, statement)) ?? "",
        amount: statement ? String(restOf(data, statement)) : "",
        allocations: toValue({
          insurerId: (statement && insurerIdOf(data, statement)) ?? "",
          amounts: statement ? { [statement.id]: String(restOf(data, statement)) } : {},
        }),
      }}
      // 会社を変えたら、割り当てを入れ直す
      onValuesChange={(values, changed) =>
        changed === "insurerId"
          ? { ...values, allocations: toValue({ insurerId: values.insurerId, amounts: {} }) }
          : values
      }
      validate={({ paidOn, amount, allocations }) => {
        const total = Object.values(parse(allocations).amounts).reduce((sum, value) => sum + Number(value || 0), 0);
        return {
          paidOn: paidOn > today ? "未来の日付は選べません。" : undefined,
          amount: amount && Number(amount) <= 0 ? "0 より大きい額を入れてください。" : undefined,
          allocations:
            total !== Number(amount)
              ? `割り当ての合計が ${formatYen(total)} です。振込の額と同じにしてください。`
              : undefined,
        };
      }}
      onSave={({ insurerId, paidOn, amount, transferName, allocations }) => {
        addPayment({
          insurerId,
          paidOn,
          amount: Number(amount),
          transferName,
          allocations: Object.entries(parse(allocations).amounts)
            .filter(([, value]) => Number(value) > 0)
            .map(([statementId, value]) => ({ statementId, amount: Number(value) })),
        });
        onClose();
      }}
    />
  );
}

function AllocationList({
  id,
  statements,
  insurerIdOf,
  labelOf,
  restOf,
  value,
  onChange,
}: {
  id: string;
  statements: Statement[];
  insurerIdOf: (statement: Statement) => string | undefined;
  labelOf: (statement: Statement) => string;
  restOf: (statement: Statement) => number;
  value: string;
  onChange: (value: string) => void;
}) {
  const { insurerId, amounts } = parse(value);
  const setAmount = (statementId: string, amount: string) =>
    onChange(toValue({ insurerId, amounts: { ...amounts, [statementId]: amount } }));
  return (
    <ul id={id} className="divide-y rounded-lg bg-muted px-4 py-1">
      {statements
        .filter((s) => insurerIdOf(s) === insurerId)
        .map((s) => (
          <li key={s.id} className="flex items-center gap-3 py-2">
            <span className="min-w-0 flex-1">
              {labelOf(s)}
              <span className="block text-xs text-muted-foreground">
                残り {formatYen(restOf(s))}
                {s.dueOn && `　予定日 ${formatShortDate(s.dueOn)}`}
              </span>
            </span>
            <button
              type="button"
              className="rounded-full px-2.5 py-1 text-xs text-info outline-none hover:bg-background focus-visible:ring-2 focus-visible:ring-ring"
              onClick={() => setAmount(s.id, String(restOf(s)))}
            >
              全額
            </button>
            <Input
              type="number"
              min={0}
              aria-label={`${labelOf(s)}の入金額`}
              className="w-32 bg-background text-right"
              value={amounts[s.id] ?? ""}
              onChange={(event) => setAmount(s.id, event.target.value)}
            />
            円
          </li>
        ))}
    </ul>
  );
}

/** D34 差額の扱い（UC-085 の手順 5、A2、BR-345） */
export function ShortfallDialog({ statement, onClose }: { statement: Statement; onClose: () => void }) {
  const { data } = useFakeStore();
  const { settleShortfall } = useAccidents();
  const rest = restOf(data, statement);
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={rest > 0 ? "差額の扱い" : "多く入金された分の扱い"}
      description={`請求 ${formatYen(statement.billedAmount)} のうち、${formatYen(Math.abs(rest))} が${rest > 0 ? "入金されていません" : "多く入っています"}。`}
      fields={[
        {
          name: "handling",
          label: "扱い",
          type: "select",
          options: rest > 0 ? SHORTFALL_HANDLINGS : OVERPAID_HANDLINGS,
          required: true,
        },
        { name: "reason", label: "理由", type: "textarea", required: true, maxLength: 1000 },
        {
          name: "isExplained",
          label: "患者に説明した",
          type: "check",
          when: ({ handling }) => handling === "患者に請求する",
        },
      ]}
      initial={{ handling: statement.shortfallHandling ?? "", reason: statement.shortfallReason ?? "" }}
      validate={({ handling, isExplained }) => ({
        isExplained:
          handling === "患者に請求する" && !isExplained ? "患者に説明してから、請求を作ってください。" : undefined,
      })}
      note={({ handling }) => <HandlingNote handling={handling} rest={rest} />}
      onSave={({ handling, reason }) => {
        settleShortfall(statement, { handling: handling as ShortfallHandling, reason });
        onClose();
      }}
    />
  );
}

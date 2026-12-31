"use client";

import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { Input } from "@/components/ui/input";
import { textOrNull } from "@/features/settings/master-values";
import { graphql } from "@/gql";
import type { InsurerClaimsQuery } from "@/gql/graphql";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction } from "@/lib/query";
import { OVERPAID_HANDLINGS, SHORTFALL_HANDLINGS, type ShortfallHandling } from "./types";

const REGISTER = graphql(`
  mutation RegisterInsurerPayment($input: InsurerPaymentInput!) {
    registerInsurerPayment(input: $input) {
      payment {
        id
      }
    }
  }
`);

const SETTLE = graphql(`
  mutation SettleStatementDifference($id: Long!, $handling: AccidentStatementShortfallHandling!, $reason: String!) {
    settleStatementDifference(id: $id, handling: $handling, reason: $reason) {
      id
    }
  }
`);

export type Claim = InsurerClaimsQuery["insurerClaims"][number];

/** 入金を登録できる明細書。差額の扱いを決めて閉じたものは、残りが 0 円になる */
export const isWaiting = ({ month: { statement, collection } }: Claim) =>
  (statement?.status === "送付済" || statement?.status === "一部入金") && Number(collection?.remainingAmount ?? 0) > 0;
const restOf = ({ month }: Claim) => Number(month.collection?.remainingAmount ?? 0);

/** 割り当て。入力欄の値は文字だけなので、JSON にして持つ */
type Allocations = { insurerId: string; amounts: Record<string, string> };
const parse = (value: string): Allocations => JSON.parse(value);
const toValue = (allocations: Allocations) => JSON.stringify(allocations);

/** D33 保険会社からの入金（UC-085 の手順 3、A1） */
export function PaymentDialog({
  claims,
  claim,
  today,
  onClose,
}: {
  /** 入金を待っているもの */
  claims: Claim[];
  /** 一覧で選んでいるもの */
  claim?: Claim;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const waiting = claims.filter(isWaiting);
  const insurers = [...new Map(waiting.map(({ insurer }) => [insurer.id, insurer.name]))];
  const selected = claim && isWaiting(claim) ? claim : undefined;
  const insurerId = selected ? String(selected.insurer.id) : "";

  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title="保険会社からの入金"
      description="1 回の振込に何人分も入っているときは、明細書ごとに額を分けます。患者の領収には入りません。"
      fields={[
        {
          name: "insurerId",
          label: "保険会社",
          type: "select",
          options: insurers.map(([id, name]) => ({ value: String(id), label: name })),
          required: true,
          width: "half",
        },
        { name: "paidOn", label: "入金日", type: "date", required: true, width: "half" },
        { name: "amount", label: "振込の額", type: "number", unit: "円", required: true, width: "half" },
        { name: "transferName", label: "振込の名義", maxLength: 200, width: "half" },
        {
          name: "allocations",
          label: "明細書への割り当て",
          type: "custom",
          when: (v) => !!v.insurerId,
          render: ({ id, value, onChange }) => (
            <AllocationList id={id} claims={waiting} value={value} onChange={onChange} />
          ),
        },
      ]}
      initial={{
        paidOn: today,
        insurerId,
        amount: selected ? String(restOf(selected)) : "",
        allocations: toValue({
          insurerId,
          amounts: selected ? { [selected.month.statement!.id]: String(restOf(selected)) } : {},
        }),
      }}
      // 会社を変えたら、割り当てを入れ直す
      onValuesChange={(values, changed) =>
        changed === "insurerId"
          ? { ...values, allocations: toValue({ insurerId: values.insurerId, amounts: {} }) }
          : values
      }
      validate={({ amount, allocations }) => {
        const total = Object.values(parse(allocations).amounts).reduce((sum, value) => sum + Number(value || 0), 0);
        return {
          allocations:
            total !== Number(amount)
              ? `割り当ての合計が ${formatYen(total)} です。振込の額と同じにしてください。`
              : undefined,
        };
      }}
      onSave={async (v) => {
        await act(REGISTER, {
          input: {
            autoInsurerId: Number(v.insurerId),
            paidOn: v.paidOn,
            amount: v.amount,
            transferName: textOrNull(v.transferName),
            allocations: Object.entries(parse(v.allocations).amounts)
              .filter(([, amount]) => Number(amount) > 0)
              .map(([statementId, amount]) => ({ statementId: Number(statementId), amount })),
          },
        });
        onClose();
      }}
    />
  );
}

function AllocationList({
  id,
  claims,
  value,
  onChange,
}: {
  id: string;
  claims: Claim[];
  value: string;
  onChange: (value: string) => void;
}) {
  const { insurerId, amounts } = parse(value);
  const setAmount = (statementId: number, amount: string) =>
    onChange(toValue({ insurerId, amounts: { ...amounts, [statementId]: amount } }));
  return (
    <ul id={id} className="divide-y rounded-lg bg-muted px-4 py-1">
      {claims
        .filter(({ insurer }) => String(insurer.id) === insurerId)
        .map((claim) => {
          const statement = claim.month.statement!;
          const label = `${claim.patient.name}　${formatMonth(claim.month.treatmentMonth)}　${claim.month.scope}`;
          return (
            <li key={statement.id} className="flex items-center gap-3 py-2">
              <span className="min-w-0 flex-1">
                {label}
                <span className="block text-xs text-muted-foreground">
                  残り {formatYen(restOf(claim))}
                  {statement.dueOn && `　予定日 ${formatShortDate(statement.dueOn)}`}
                </span>
              </span>
              <button
                type="button"
                className="rounded-full px-2.5 py-1 text-xs text-info outline-none hover:bg-background focus-visible:ring-2 focus-visible:ring-ring"
                onClick={() => setAmount(statement.id, String(restOf(claim)))}
              >
                全額
              </button>
              <Input
                type="number"
                min={0}
                aria-label={`${label}の入金額`}
                className="w-32 bg-background text-right"
                value={amounts[statement.id] ?? ""}
                onChange={(event) => setAmount(statement.id, event.target.value)}
              />
              円
            </li>
          );
        })}
    </ul>
  );
}

/** D34 差額の扱い（UC-085 の手順 5、A2、BR-345） */
export function ShortfallDialog({ claim: { month }, onClose }: { claim: Claim; onClose: () => void }) {
  const act = useAction();
  const statement = month.statement!;
  const rest = Number(statement.billedAmount) - Number(month.collection?.paidAmount ?? 0);
  // 受け取りを任された分の残りは、もとの会計の未収として、患者に請求してある
  const shortfalls = SHORTFALL_HANDLINGS.filter(
    (handling) => handling !== "患者に請求する" || statement.purpose !== "委任による請求",
  );
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title={rest > 0 ? "差額の扱い" : "多く入金された分の扱い"}
      description={`請求 ${formatYen(Number(statement.billedAmount))} のうち、${formatYen(Math.abs(rest))} が${rest > 0 ? "入金されていません" : "多く入っています"}。`}
      fields={[
        {
          name: "handling",
          label: "扱い",
          type: "select",
          options: rest > 0 ? shortfalls : OVERPAID_HANDLINGS,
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
      onSave={async ({ handling, reason }) => {
        await act(SETTLE, { id: statement.id, handling: handling as ShortfallHandling, reason });
        onClose();
      }}
    />
  );
}

/** 選んだ扱いで、この後どうなるか */
export function HandlingNote({ handling, rest }: { handling: string | undefined; rest: number }) {
  switch (handling) {
    case "応じる":
      return <Notice tone="info">残りを 0 円として閉じます。一覧の「入金済」に移ります。</Notice>;
    case "患者に請求する":
      return (
        <Notice tone="pending" title={`患者に ${formatYen(rest)} を請求します`}>
          診療費を払う責任は、原則として患者にあります。差額だけの請求を、患者の会計に作ります。
        </Notice>
      );
    case "再請求する":
      return <Notice tone="info">残りは一覧に残ります。保険会社との連絡も記録してください。</Notice>;
    case "次の請求に回す":
      return (
        <Notice tone="info">
          次の明細書の額は変わりません。次の入金を登録するときに、この分を差し引いてください。
        </Notice>
      );
    case "保険会社に返す":
      return <Notice tone="info">返した日は、保険会社との連絡に記録してください。</Notice>;
    default:
      return null;
  }
}

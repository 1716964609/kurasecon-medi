"use client";

import { FormDialog } from "@/components/form-dialog";
import { useCombinations } from "@/features/billing/accounting";
import { graphql } from "@/gql";
import type { AccidentMonthInput } from "@/gql/graphql";
import { addDays, addMonths, formatMonth } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import type { ReceiptRow } from "./receipts";

const MONTHS = graphql(`
  query AccidentInsuranceMonths($patientId: Long!) {
    accidentInsuranceMonths(patientId: $patientId) {
      insurance {
        id
        injuredOn
      }
      months {
        id
        yearMonth
        scope
        outcome
        newOrContinued
        periodStart
        periodEnd
        actualDays
        claimCount
      }
    }
  }
`);

const SUGGESTION = graphql(`
  query SuggestAccidentMonth($id: Long!, $scope: AccidentInsuranceMonthScope, $yearMonth: String!) {
    suggestAccidentInsuranceMonth(accidentInsuranceId: $id, scope: $scope, yearMonth: $yearMonth) {
      outcome
      newOrContinued
      periodStart
      periodEnd
      claimCount
    }
  }
`);

const SAVE = graphql(`
  mutation SaveAccidentMonth($id: Long!, $input: AccidentMonthInput!) {
    saveAccidentInsuranceMonth(accidentInsuranceId: $id, input: $input) {
      id
    }
  }
`);

/** D16 労災の当月の情報（UC-072）。まだなければ、前の月の登録から求めた案を入れておく（A3） */
export function AccidentDialog({ row, onClose }: { row: ReceiptRow; onClose: () => void }) {
  const act = useAction();
  const { patient, receipt } = row;
  const yearMonth = receipt.treatmentMonth;
  const combinations = useCombinations(patient.id, receipt.periodEnd);
  const accidentInsuranceId = combinations.find(
    ({ id }) => id === receipt.insuranceCombinationId,
  )?.patientAccidentInsuranceId;
  const { data } = useData(MONTHS, { patientId: patient.id });
  const accident = data?.accidentInsuranceMonths.find(({ insurance }) => insurance.id === accidentInsuranceId);
  const saved = accident?.months.find(
    (month) => month.yearMonth === yearMonth && month.scope !== otherScope(receipt.scope),
  );
  const suggestion = useData(
    SUGGESTION,
    { id: accidentInsuranceId ?? 0, scope: "入外共通", yearMonth },
    { enabled: !!accidentInsuranceId && data !== undefined && !saved },
  );
  // 前の月の登録がなければ、案は断られる。初めての月として、決まった値から始める
  const initial =
    saved ??
    suggestion.data?.suggestAccidentInsuranceMonth ??
    (suggestion.error && firstMonth(yearMonth, accident?.insurance.injuredOn));
  if (!initial || !accidentInsuranceId) return null;

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="労災の当月の情報"
      description={`${patient.name}　${patient.patientNumber}　${formatMonth(yearMonth)}診療${
        suggestion.data && !saved ? "　前の月の登録から求めた案です。確かめて保存してください。" : ""
      }`}
      fields={[
        {
          name: "scope",
          label: "区分",
          type: "select",
          options: ["入外共通", "外来", "入院"],
          required: true,
          width: "half",
          disabled: saved !== undefined,
        },
        {
          name: "claimCount",
          label: "請求回数",
          type: "number",
          unit: "回",
          required: true,
          width: "half",
        },
        {
          name: "outcome",
          label: "転帰",
          type: "select",
          options: ["治ゆ", "継続", "転医", "中止", "死亡"],
          required: true,
          width: "half",
        },
        {
          name: "newOrContinued",
          label: "新継再別",
          type: "select",
          options: ["初診", "転医始診", "継続", "再発"],
          required: true,
          width: "half",
        },
        { name: "periodStart", label: "療養期間の初日", type: "date", required: true, width: "half" },
        { name: "periodEnd", label: "療養期間の末日", type: "date", required: true, width: "half" },
        { name: "actualDays", label: "診療実日数（空なら、会計から数える）", type: "number", unit: "日" },
      ]}
      initial={{
        scope: saved?.scope ?? "入外共通",
        claimCount: String(initial.claimCount),
        outcome: initial.outcome,
        newOrContinued: initial.newOrContinued,
        periodStart: initial.periodStart,
        periodEnd: initial.periodEnd,
        actualDays: String(saved?.actualDays ?? ""),
      }}
      onSave={async (values) => {
        await act(SAVE, {
          id: accidentInsuranceId,
          input: {
            yearMonth,
            scope: values.scope,
            outcome: values.outcome,
            newOrContinued: values.newOrContinued,
            periodStart: values.periodStart,
            periodEnd: values.periodEnd,
            claimCount: Number(values.claimCount),
            actualDays: values.actualDays ? Number(values.actualDays) : null,
          } as AccidentMonthInput,
        });
        onClose();
      }}
    />
  );
}

/** 初めて登録する月。療養は、負傷した日から始まる */
const firstMonth = (yearMonth: string, injuredOn: string | null = null) => ({
  outcome: "継続",
  newOrContinued: "初診",
  periodStart: injuredOn?.startsWith(yearMonth) ? injuredOn : `${yearMonth}-01`,
  periodEnd: addDays(addMonths(`${yearMonth}-01`, 1), -1),
  claimCount: 1,
});

const otherScope = (scope: "外来" | "入院") => (scope === "外来" ? "入院" : "外来");

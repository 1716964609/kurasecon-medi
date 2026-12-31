"use client";

import { FormDialog } from "@/components/form-dialog";
import { graphql } from "@/gql";
import { formatMonth } from "@/lib/format";
import { useAction } from "@/lib/query";
import type { CriterionStatus } from "./standards";

const ENTER = graphql(`
  mutation EnterCriterionResult(
    $criterionId: Long!
    $standardId: Long!
    $yearMonth: String!
    $numerator: Decimal!
    $denominator: Decimal!
  ) {
    enterCriterionResult(
      facilityCriterionId: $criterionId
      facilityStandardId: $standardId
      yearMonth: $yearMonth
      numerator: $numerator
      denominator: $denominator
    ) {
      id
    }
  }
`);

/** 自動で計算できない条件の、分子と分母を入れる（UC-055） */
export function ResultDialog({
  standardId,
  criterion,
  yearMonth,
  result,
  onClose,
}: {
  standardId: number;
  criterion: CriterionStatus["criterion"];
  yearMonth: string;
  /** 入れた結果を直すときに渡す */
  result?: CriterionStatus["result"];
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${formatMonth(yearMonth)}の実績を入れる`}
      description={`${criterion.name}　${criterion.formula}`}
      fields={[
        { name: "numerator", label: "分子", type: "number", required: true, width: "half" },
        { name: "denominator", label: "分母", type: "number", required: true, width: "half" },
      ]}
      initial={
        result ? { numerator: String(Number(result.numerator)), denominator: String(Number(result.denominator)) } : {}
      }
      onSave={async ({ numerator, denominator }) => {
        await act(ENTER, { criterionId: criterion.id, standardId, yearMonth, numerator, denominator });
        onClose();
      }}
    />
  );
}

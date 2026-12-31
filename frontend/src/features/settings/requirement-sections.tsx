"use client";

import type { FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { AllFacilityCriteriaQuery, FacilityCriterionInput } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { medicineField, procedureField } from "./code-field";
import { MasterSection } from "./master-section";
import { decimalText, numberOrNull, numberText, textOrNull } from "./master-values";
import { useMedicineNames, useProcedureNames } from "./national-names";

// S31 のうち、施設基準の条件と、看護必要度の項目（UC-005 の A2）

const CRITERIA = graphql(`
  query AllFacilityCriteria {
    facilityCriteria {
      id
      notation
      name
      formula
      exclusion
      periodType
      threshold
      comparison
      toleranceMonths
      formNumber
      rounding
      effectiveFrom
      effectiveTo
    }
  }
`);

const REGISTER_CRITERION = graphql(`
  mutation RegisterFacilityCriterion($input: FacilityCriterionInput!) {
    registerFacilityCriterion(input: $input) {
      id
    }
  }
`);

const END_CRITERION = graphql(`
  mutation EndFacilityCriterion($id: Long!, $lastDay: Date!) {
    endFacilityCriterion(id: $id, effectiveTo: $lastDay) {
      id
    }
  }
`);

type Criterion = AllFacilityCriteriaQuery["facilityCriteria"][number];

const PERIOD_TYPES = ["直近１月", "直近３月", "直近４月", "直近６月", "直近１年", "前年１～１２月", "前年度"];

const toCriterion = (v: FormValues): Omit<FacilityCriterionInput, "effectiveFrom"> => ({
  notation: v.notation,
  name: v.name,
  formula: v.formula,
  exclusion: textOrNull(v.exclusion),
  periodType: v.periodType as Criterion["periodType"],
  threshold: v.threshold,
  comparison: v.comparison as Criterion["comparison"],
  toleranceMonths: numberOrNull(v.toleranceMonths),
  formNumber: textOrNull(v.formNumber),
  rounding: v.rounding as Criterion["rounding"],
});

export function FacilityCriterionSection() {
  const query = useData(CRITERIA, {});
  const act = useAction();
  return (
    <MasterSection
      title="施設基準の条件"
      note="施設基準の画面で、毎月の実績と比べます。変えるときは、いまの条件を終えて、複製します"
      query={query}
      rows={(query.data?.facilityCriteria ?? []).map((criterion) => ({
        ...criterion,
        validFrom: criterion.effectiveFrom,
        validTo: criterion.effectiveTo,
      }))}
      needsStart
      nameHeader="条件"
      nameOf={(criterion) => criterion.name}
      searchOf={(criterion) => [criterion.notation, criterion.formula]}
      columns={[
        { header: "略称", width: "w-28", wrap: true, cell: (criterion) => criterion.notation },
        {
          header: "基準値",
          width: "w-28",
          cell: (criterion) => `${decimalText(criterion.threshold)} ${criterion.comparison}`,
        },
        { header: "実績の期間", width: "w-28", cell: (criterion) => criterion.periodType },
        { header: "様式", width: "w-20", cell: (criterion) => criterion.formNumber ?? "―" },
      ]}
      fields={[
        { name: "notation", label: "施設基準の略称", required: true, width: "half" },
        { name: "name", label: "条件", placeholder: "例：直近３月の平均在院日数", required: true, width: "half" },
        { name: "formula", label: "分子と分母の定義", type: "textarea", required: true },
        { name: "exclusion", label: "計算から除く患者または日" },
        { name: "threshold", label: "基準値", type: "number", required: true, width: "third" },
        {
          name: "comparison",
          label: "比べ方",
          type: "select",
          options: ["以上", "以下", "未満"],
          required: true,
          width: "third",
        },
        {
          name: "rounding",
          label: "端数処理",
          type: "select",
          options: ["切上げ", "切捨て", "四捨五入", "なし"],
          required: true,
          width: "third",
        },
        {
          name: "periodType",
          label: "実績の期間",
          type: "select",
          options: PERIOD_TYPES,
          required: true,
          width: "third",
        },
        {
          name: "toleranceMonths",
          label: "一時的な変動が認められる月数",
          type: "number",
          unit: "月",
          width: "third",
        },
        { name: "formNumber", label: "届け出の様式", width: "third" },
      ]}
      toValues={(criterion) => ({
        notation: criterion.notation,
        name: criterion.name,
        formula: criterion.formula,
        exclusion: criterion.exclusion ?? "",
        threshold: decimalText(criterion.threshold),
        comparison: criterion.comparison,
        rounding: criterion.rounding,
        periodType: criterion.periodType,
        toleranceMonths: numberText(criterion.toleranceMonths),
        formNumber: criterion.formNumber ?? "",
      })}
      onRegister={(values, { validFrom, validTo }) =>
        act(REGISTER_CRITERION, {
          input: { ...toCriterion(values), effectiveFrom: validFrom!, effectiveTo: validTo },
        })
      }
      onEnd={({ id }, lastDay) => act(END_CRITERION, { id, lastDay })}
    />
  );
}

const NEED_ITEMS = graphql(`
  query AllNursingNeedItems {
    nursingNeedItems {
      id
      itemCode
      points
      maxDays
      medicalProcedureMasterId
      medicineMasterId
      effectiveFrom
    }
  }
`);

const REGISTER_NEED_ITEM = graphql(`
  mutation RegisterNursingNeedItem($input: NursingNeedItemInput!) {
    registerNursingNeedItem(input: $input) {
      id
    }
  }
`);

export function NursingNeedItemSection() {
  const query = useData(NEED_ITEMS, {});
  const act = useAction();
  const rows = query.data?.nursingNeedItems ?? [];
  const procedures = useProcedureNames(rows.map((item) => item.medicalProcedureMasterId));
  const medicines = useMedicineNames(rows.map((item) => item.medicineMasterId));
  return (
    <MasterSection
      title="看護必要度の項目"
      note="A 項目と C 項目に数える、行為と薬の対応です"
      query={query}
      rows={rows}
      nameHeader="項目"
      nameOf={(item) => item.itemCode}
      columns={[
        {
          header: "行為か薬",
          width: "w-1/3",
          cell: (item) =>
            item.medicineMasterId === null
              ? procedures.nameOf(item.medicalProcedureMasterId)
              : medicines.nameOf(item.medicineMasterId),
        },
        { header: "点数", width: "w-20", align: "right", cell: (item) => item.points },
        {
          header: "数える日数",
          width: "w-28",
          align: "right",
          cell: (item) => (item.maxDays === null ? "―" : `${item.maxDays} 日`),
        },
        { header: "適用開始日", width: "w-32", cell: (item) => formatShortDate(item.effectiveFrom) },
      ]}
      fields={[
        { name: "itemCode", label: "項目（例：A2、C15）", required: true, width: "half" },
        {
          name: "target",
          label: "対象",
          type: "select",
          options: ["診療行為", "医薬品"],
          required: true,
          width: "half",
        },
        procedureField({
          name: "procedureCode",
          label: "診療行為",
          required: true,
          when: (v) => v.target === "診療行為",
        }),
        medicineField({ name: "medicineCode", label: "医薬品", required: true, when: (v) => v.target === "医薬品" }),
        { name: "points", label: "点数", type: "number", unit: "点", required: true, width: "third" },
        { name: "maxDays", label: "実施日から数える日数", type: "number", unit: "日", width: "third" },
        { name: "startsOn", label: "適用開始日", type: "date", required: true, width: "third" },
      ]}
      toValues={(item) => ({
        itemCode: item.itemCode,
        target: item.medicineMasterId === null ? "診療行為" : "医薬品",
        procedureCode: procedures.codeOf(item.medicalProcedureMasterId),
        medicineCode: medicines.codeOf(item.medicineMasterId),
        points: String(item.points),
        maxDays: numberText(item.maxDays),
        startsOn: item.effectiveFrom,
      })}
      onRegister={(values) =>
        act(REGISTER_NEED_ITEM, {
          input: {
            itemCode: values.itemCode,
            procedureCode: textOrNull(values.procedureCode),
            medicineCode: textOrNull(values.medicineCode),
            points: Number(values.points),
            maxDays: numberOrNull(values.maxDays),
            effectiveFrom: values.startsOn,
          },
        })
      }
    />
  );
}

"use client";

import { useState } from "react";
import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { AllMeasurementCategoriesQuery, MeasurementItemInput, NursingProblemInput } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { MasterSection } from "./master-section";
import { MasterTabs } from "./master-tabs";
import { decimalText, flag, isYes, numberOrNull, numberText, textOrNull } from "./master-values";
import { useCan } from "./permissions";

/** S37 記録とデータの項目（UC-028、UC-030、UC-031、UC-015） */
export function RecordItemsScreen() {
  return (
    <MasterTabs
      current="記録とデータの項目"
      tabs={{
        記録の分類: DocumentTypeSection,
        数値と評価の項目: MeasurementItemSection,
        看護問題: NursingProblemSection,
        ファイルのフォルダ: FolderSection,
      }}
    />
  );
}

// ---- 記録の分類

const DOCUMENT_TYPES = graphql(`
  query DocumentTypeSettings {
    clinicalDocumentTypes {
      id
      name
      isFixed
      sortOrder
    }
  }
`);

const ADD_DOCUMENT_TYPE = graphql(`
  mutation AddClinicalDocumentType($name: String!, $sortOrder: Int!) {
    addClinicalDocumentType(name: $name, sortOrder: $sortOrder) {
      id
    }
  }
`);

const UPDATE_DOCUMENT_TYPE = graphql(`
  mutation UpdateClinicalDocumentType($id: Long!, $name: String!, $sortOrder: Int!) {
    updateClinicalDocumentType(id: $id, name: $name, sortOrder: $sortOrder) {
      id
    }
  }
`);

const DELETE_DOCUMENT_TYPE = graphql(`
  mutation DeleteClinicalDocumentType($id: Long!) {
    deleteClinicalDocumentType(id: $id)
  }
`);

function DocumentTypeSection() {
  const query = useData(DOCUMENT_TYPES, {});
  const act = useAction();
  const rows = query.data?.clinicalDocumentTypes ?? [];
  const toVariables = ({ name, sortOrder }: FormValues) => ({ name, sortOrder: Number(sortOrder) });
  return (
    <MasterSection
      title="記録の分類"
      note="入院、看護、リハビリ、手術は、順序だけを変えられます"
      isOpenToAll
      query={query}
      rows={rows}
      nameOf={(row) => row.name}
      columns={[
        { header: "順序", width: "w-20", align: "right", cell: (row) => row.sortOrder },
        {
          header: "種類",
          width: "w-32",
          cell: (row) => (row.isFixed ? <Badge variant="secondary">固定</Badge> : "院内で追加"),
        },
      ]}
      fields={[
        { name: "name", label: "名称", required: true, width: "half" },
        { name: "sortOrder", label: "順序", type: "number", required: true, width: "half" },
      ]}
      initial={{ sortOrder: String(Math.max(0, ...rows.map((row) => row.sortOrder)) + 1) }}
      toValues={(row) => ({ name: row.name, sortOrder: String(row.sortOrder) })}
      lockedFields={(row) => (row.isFixed ? ["name"] : [])}
      isKept={(row) => row.isFixed}
      onRegister={(values) => act(ADD_DOCUMENT_TYPE, toVariables(values))}
      onUpdate={({ id }, values) => act(UPDATE_DOCUMENT_TYPE, { id, ...toVariables(values) })}
      onRemove={({ id }) => act(DELETE_DOCUMENT_TYPE, { id })}
    />
  );
}

// ---- 数値と評価の項目

const MEASUREMENT_CATEGORIES = graphql(`
  query AllMeasurementCategories {
    measurementCategories {
      category {
        id
        name
        sortOrder
      }
      items {
        item {
          id
          name
          section
          description
          inputType
          unit
          decimalPlaces
          aggregateMethod
          isRequired
          isVisibleByDefault
          abolishedOn
        }
        options {
          label
          score
        }
        normalRanges {
          ageGroup
          lowerLimit
          upperLimit
        }
      }
    }
  }
`);

const REGISTER_CATEGORY = graphql(`
  mutation RegisterMeasurementCategory($name: String!, $sortOrder: Int!) {
    registerMeasurementCategory(name: $name, sortOrder: $sortOrder) {
      id
    }
  }
`);

const REGISTER_ITEM = graphql(`
  mutation RegisterMeasurementItem($categoryId: Long!, $input: MeasurementItemInput!) {
    registerMeasurementItem(measurementCategoryId: $categoryId, input: $input) {
      id
    }
  }
`);

const UPDATE_ITEM = graphql(`
  mutation UpdateMeasurementItem($id: Long!, $input: MeasurementItemChangeInput!) {
    updateMeasurementItem(id: $id, input: $input) {
      id
    }
  }
`);

const ABOLISH_ITEM = graphql(`
  mutation AbolishMeasurementItem($id: Long!) {
    abolishMeasurementItem(id: $id) {
      id
    }
  }
`);

const CHANGE_RANGES = graphql(`
  mutation ChangeNormalRanges($id: Long!, $effectiveFrom: Date!, $ranges: [NormalRangeInput!]!) {
    changeNormalRanges(measurementItemId: $id, effectiveFrom: $effectiveFrom, ranges: $ranges) {
      id
    }
  }
`);

type ItemView = AllMeasurementCategoriesQuery["measurementCategories"][number]["items"][number];
type NormalRangeRow = Pick<ItemView["normalRanges"][number], "ageGroup" | "lowerLimit" | "upperLimit">;
type Item = ItemView["item"] & Pick<ItemView, "options" | "normalRanges"> & { category: { id: number; name: string } };

const INPUT_TYPES = ["文字", "数字", "日付", "日時", "時刻", "単一選択", "複数選択", "ファイル", "合計"];
/** 正常範囲を付けられる入力形式 */
const NUMERIC_TYPES = ["数字", "合計"];
const isNumeric = (v: FormValues) => NUMERIC_TYPES.includes(v.inputType);

const RANGES: FormField = {
  name: "normalRanges",
  label: "年齢の区分ごとの正常範囲",
  type: "rows",
  columns: [
    {
      name: "ageGroup",
      label: "年齢の区分",
      type: "select",
      options: ["成人", "学童", "幼児", "乳児"],
      required: true,
      width: "third",
    },
    { name: "lowerLimit", label: "下限", type: "number", width: "third" },
    { name: "upperLimit", label: "上限", type: "number", width: "third" },
  ],
};

const toRanges = (value: string | undefined): NormalRangeRow[] =>
  (value ? (JSON.parse(value) as FormValues[]) : []).map((row) => ({
    ageGroup: row.ageGroup as NormalRangeRow["ageGroup"],
    lowerLimit: textOrNull(row.lowerLimit),
    upperLimit: textOrNull(row.upperLimit),
  }));

const rangeValue = (ranges: NormalRangeRow[]) =>
  ranges.length === 0
    ? ""
    : JSON.stringify(
        ranges.map(({ ageGroup, lowerLimit, upperLimit }) => ({
          ageGroup,
          lowerLimit: decimalText(lowerLimit),
          upperLimit: decimalText(upperLimit),
        })),
      );

function MeasurementItemSection() {
  const query = useData(MEASUREMENT_CATEGORIES, {});
  const act = useAction();
  const canEdit = useCan("マスター編集");
  const [dialog, setDialog] = useState<"分類" | Item | null>(null);
  const today = useNow()?.slice(0, 10) ?? "";
  const categories = query.data?.measurementCategories ?? [];
  return (
    <>
      <MasterSection
        title="数値と評価の項目"
        note="入力形式と選択肢は変えられません。廃止して、新しく作ります"
        query={query}
        rows={categories.flatMap(({ category, items }) =>
          items.map(({ item, options, normalRanges }): Item => ({ ...item, options, normalRanges, category })),
        )}
        nameHeader="項目"
        nameOf={(item) => item.name}
        searchOf={(item) => [item.category.name, item.section]}
        actions={
          <Button variant="secondary" disabled={!canEdit} onClick={() => setDialog("分類")}>
            分類を追加
          </Button>
        }
        columns={[
          { header: "分類", width: "w-36", cell: (item) => item.category.name },
          { header: "入力形式", width: "w-24", cell: (item) => item.inputType },
          { header: "正常範囲（成人）", width: "w-36", cell: adultRange },
          {
            header: "状態",
            width: "w-32",
            cell: (item) =>
              item.abolishedOn ? <Badge variant="outline">{formatShortDate(item.abolishedOn)} 廃止</Badge> : "使用中",
          },
        ]}
        rowActions={(item) =>
          NUMERIC_TYPES.includes(item.inputType) && (
            <Button
              variant="ghost"
              size="xs"
              className="text-info hover:text-info"
              aria-label={`${item.name}の正常範囲を変える`}
              disabled={!canEdit || item.abolishedOn !== null}
              onClick={() => setDialog(item)}
            >
              範囲
            </Button>
          )
        }
        newFields={[
          {
            name: "categoryId",
            label: "分類",
            type: "select",
            options: categories.map(({ category: { id, name } }) => ({ value: String(id), label: name })),
            required: true,
            width: "half",
          },
          { name: "inputType", label: "入力形式", type: "select", options: INPUT_TYPES, required: true, width: "half" },
          { name: "unit", label: "単位", width: "half", when: isNumeric },
          { name: "decimalPlaces", label: "小数点以下の桁数", type: "number", width: "half", when: isNumeric },
          {
            name: "aggregateMethod",
            label: "合計の方法",
            type: "select",
            options: ["合計", "平均", "最大", "最小"],
            required: true,
            when: (v) => v.inputType === "合計",
          },
          {
            name: "options",
            label: "選択肢",
            type: "rows",
            required: true,
            columns: [
              { name: "label", label: "表示", required: true, width: "half" },
              { name: "score", label: "点数", type: "number", width: "half" },
            ],
            when: (v) => v.inputType === "単一選択" || v.inputType === "複数選択",
          },
          { ...RANGES, when: isNumeric },
        ]}
        fields={[
          { name: "name", label: "項目名", required: true, width: "half" },
          { name: "section", label: "セクション（見出し）", width: "half" },
          { name: "description", label: "入力するときの説明" },
          { name: "isRequired", label: "必須", type: "check", width: "half" },
          { name: "isVisibleByDefault", label: "初めから表示する", type: "check", width: "half" },
        ]}
        initial={{ isVisibleByDefault: YES }}
        toValues={toValues}
        protect={(item) => (item.abolishedOn ? "廃止した項目です" : undefined)}
        onRegister={(values) =>
          act(REGISTER_ITEM, { categoryId: Number(values.categoryId), input: toItemInput(values) })
        }
        onUpdate={({ id }, values) =>
          act(UPDATE_ITEM, {
            id,
            input: {
              name: values.name,
              section: textOrNull(values.section),
              description: textOrNull(values.description),
              isRequired: isYes(values.isRequired),
              isVisibleByDefault: isYes(values.isVisibleByDefault),
            },
          })
        }
        onRemove={({ id }) => act(ABOLISH_ITEM, { id })}
        removal={{
          label: "廃止",
          title: "項目を廃止しますか",
          description: (item) =>
            `「${item.name}」は、今日から入力できなくなります。元には戻せません。過去の値は残ります。`,
        }}
      />
      {dialog === "分類" && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title="分類を追加"
          fields={[
            { name: "name", label: "名称", required: true, width: "half" },
            { name: "sortOrder", label: "順序", type: "number", required: true, width: "half" },
          ]}
          initial={{ sortOrder: String(Math.max(0, ...categories.map((c) => c.category.sortOrder)) + 1) }}
          onSave={async ({ name, sortOrder }) => {
            await act(REGISTER_CATEGORY, { name, sortOrder: Number(sortOrder) });
            setDialog(null);
          }}
        />
      )}
      {dialog !== null && dialog !== "分類" && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title={`${dialog.name}の正常範囲を変える`}
          description="適用日より前の記録の判定は、変わりません。"
          fields={[{ name: "effectiveFrom", label: "適用日", type: "date", required: true, width: "half" }, RANGES]}
          initial={{ effectiveFrom: today, normalRanges: rangeValue(dialog.normalRanges) }}
          onSave={async ({ effectiveFrom, normalRanges }) => {
            await act(CHANGE_RANGES, { id: dialog.id, effectiveFrom, ranges: toRanges(normalRanges) });
            setDialog(null);
          }}
        />
      )}
    </>
  );
}

function adultRange({ normalRanges, unit }: Item) {
  const range = normalRanges.find(({ ageGroup }) => ageGroup === "成人");
  return range ? `${decimalText(range.lowerLimit)}～${decimalText(range.upperLimit)} ${unit ?? ""}` : "―";
}

const toValues = (item: Item): FormValues => ({
  categoryId: String(item.category.id),
  inputType: item.inputType,
  unit: item.unit ?? "",
  decimalPlaces: numberText(item.decimalPlaces),
  aggregateMethod: item.aggregateMethod ?? "",
  options:
    item.options.length === 0
      ? ""
      : JSON.stringify(item.options.map(({ label, score }) => ({ label, score: numberText(score) }))),
  normalRanges: rangeValue(item.normalRanges),
  name: item.name,
  section: item.section ?? "",
  description: item.description ?? "",
  isRequired: flag(item.isRequired),
  isVisibleByDefault: flag(item.isVisibleByDefault),
});

const toItemInput = (v: FormValues): MeasurementItemInput => ({
  name: v.name,
  section: textOrNull(v.section),
  description: textOrNull(v.description),
  isRequired: isYes(v.isRequired),
  isVisibleByDefault: isYes(v.isVisibleByDefault),
  inputType: v.inputType as MeasurementItemInput["inputType"],
  unit: textOrNull(v.unit),
  decimalPlaces: numberOrNull(v.decimalPlaces),
  aggregateMethod: textOrNull(v.aggregateMethod) as MeasurementItemInput["aggregateMethod"],
  options: v.options
    ? (JSON.parse(v.options) as FormValues[]).map(({ label, score }) => ({ label, score: numberOrNull(score) }))
    : [],
  normalRanges: toRanges(v.normalRanges),
});

// ---- 看護問題

const NURSING_PROBLEMS = graphql(`
  query NursingProblemSettings {
    nursingProblems {
      id
      largeItem
      middleItem
      smallItem
      template
    }
  }
`);

const REGISTER_PROBLEM = graphql(`
  mutation RegisterNursingProblem($input: NursingProblemInput!) {
    registerNursingProblem(input: $input) {
      id
    }
  }
`);

const UPDATE_PROBLEM = graphql(`
  mutation UpdateNursingProblem($id: Long!, $input: NursingProblemInput!) {
    updateNursingProblem(id: $id, input: $input) {
      id
    }
  }
`);

const REMOVE_PROBLEM = graphql(`
  mutation RemoveNursingProblem($id: Long!) {
    removeNursingProblem(id: $id)
  }
`);

const IMPORT_PROBLEMS = graphql(`
  mutation ImportNursingProblems($csv: String!, $isCheckOnly: Boolean!) {
    importNursingProblems(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const toProblemInput = (v: FormValues): NursingProblemInput => ({
  largeItem: v.largeItem,
  middleItem: textOrNull(v.middleItem),
  smallItem: textOrNull(v.smallItem),
  template: textOrNull(v.template),
});

function NursingProblemSection() {
  const query = useData(NURSING_PROBLEMS, {});
  const act = useAction();
  return (
    <MasterSection
      title="看護問題"
      note="患者に使った問題は、変えることも消すこともできません"
      query={query}
      rows={query.data?.nursingProblems ?? []}
      nameHeader="看護問題"
      nameOf={(row) => row.smallItem ?? row.middleItem ?? row.largeItem}
      searchOf={(row) => [row.largeItem, row.middleItem, row.template]}
      columns={[
        { header: "大項目", width: "w-28", cell: (row) => row.largeItem },
        { header: "中項目", width: "w-28", cell: (row) => row.middleItem ?? "―" },
        {
          header: "ひな型",
          width: "w-1/3",
          cell: (row) => <span className="block truncate">{row.template ?? "―"}</span>,
        },
      ]}
      fields={[
        { name: "largeItem", label: "大項目", required: true, width: "third" },
        { name: "middleItem", label: "中項目", width: "third" },
        { name: "smallItem", label: "小項目", width: "third" },
        { name: "template", label: "計画のひな型の文章", type: "textarea" },
      ]}
      toValues={(row) => ({
        largeItem: row.largeItem,
        middleItem: row.middleItem ?? "",
        smallItem: row.smallItem ?? "",
        template: row.template ?? "",
      })}
      onRegister={(values) => act(REGISTER_PROBLEM, { input: toProblemInput(values) })}
      onUpdate={({ id }, values) => act(UPDATE_PROBLEM, { id, input: toProblemInput(values) })}
      onRemove={({ id }) => act(REMOVE_PROBLEM, { id })}
      csv={{
        headers: "大項目、中項目、小項目、ひな型",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_PROBLEMS, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importNursingProblems,
      }}
    />
  );
}

// ---- ファイルのフォルダ

const FOLDERS = graphql(`
  query FolderSettings {
    patientFileFolders {
      id
      name
    }
  }
`);

const REGISTER_FOLDER = graphql(`
  mutation RegisterPatientFileFolder($name: String!) {
    registerPatientFileFolder(name: $name) {
      id
    }
  }
`);

const RENAME_FOLDER = graphql(`
  mutation RenamePatientFileFolder($id: Long!, $name: String!) {
    renamePatientFileFolder(id: $id, name: $name) {
      id
    }
  }
`);

const REMOVE_FOLDER = graphql(`
  mutation RemovePatientFileFolder($id: Long!) {
    removePatientFileFolder(id: $id)
  }
`);

function FolderSection() {
  const query = useData(FOLDERS, {});
  const act = useAction();
  return (
    <MasterSection
      title="ファイルのフォルダ"
      note="すべての患者で同じフォルダを使います"
      query={query}
      rows={query.data?.patientFileFolders ?? []}
      nameOf={(row) => row.name}
      columns={[]}
      fields={[{ name: "name", label: "名称", required: true }]}
      toValues={(row) => ({ name: row.name })}
      onRegister={({ name }) => act(REGISTER_FOLDER, { name })}
      onUpdate={({ id }, { name }) => act(RENAME_FOLDER, { id, name })}
      onRemove={({ id }) => act(REMOVE_FOLDER, { id })}
    />
  );
}

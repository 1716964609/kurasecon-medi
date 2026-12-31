"use client";

import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog, SEPARATOR, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { usePatientFiles } from "@/features/files/patient-files";
import { graphql } from "@/gql";
import type { MeasurementValueInput } from "@/gql/graphql";
import { formatDateTime, toLocal, toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import type { Category } from "./data-screen";
import { useMeasurements, useMeasurementSheet, type Measurement, type SheetItem } from "./measurement-sheet";
import { aggregate, judge } from "./measurement-value";

const SAVE = graphql(`
  mutation SaveMeasurement($patientId: Long!, $input: MeasurementInput!) {
    saveMeasurement(patientId: $patientId, input: $input) {
      recordedBy
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateMeasurement($id: Long!, $values: [MeasurementValueInput!]!, $recordedAt: DateTime) {
    updateMeasurement(id: $id, values: $values, recordedAt: $recordedAt) {
      recordedBy
    }
  }
`);

const DELETE = graphql(`
  mutation DeleteMeasurement($id: Long!) {
    deleteMeasurement(id: $id) {
      recordedBy
    }
  }
`);

const REVISIONS = graphql(`
  query MeasurementRevisions($id: Long!) {
    measurementRevisions(measurementRecordId: $id) {
      editedBy
      revision {
        id
        editedAt
        content
      }
    }
  }
`);

type Props = { patientId: number; category: Category; now: string; onClose: () => void };

/** 数値と評価の入力（UC-030 の手順 3～6）。record を渡すと直す（A5、A6） */
export function MeasurementDialog({ record, ...props }: Props & { record?: { id: number; at: string } }) {
  const { patientId, category, now } = props;
  const { data: items } = useMeasurementSheet(patientId, category.id);
  const date = (record?.at ?? now).slice(0, 10);
  const { data: measurements } = useMeasurements(patientId, record && category.id, date, date);
  const measurement = measurements?.find((m) => m.record.id === record?.id);
  if (!items || (record && !measurement)) return null;
  return <Form {...props} items={items} measurement={measurement} />;
}

const MEMO = "memo-";

function Form({
  patientId,
  category,
  now,
  items,
  measurement,
  onClose,
}: Props & { items: SheetItem[]; measurement?: Measurement }) {
  const act = useAction();
  const [isDeleting, setIsDeleting] = useState(false);
  const inputs = items.filter(({ isVisible, item }) => isVisible && item.inputType !== "合計");
  const hidden = items.filter(({ isVisible }) => !isVisible).map(({ item }) => item.id);
  const { data: files } = usePatientFiles(patientId, {
    enabled: inputs.some(({ item }) => item.inputType === "ファイル"),
  });
  const fileOptions = (files?.patientFiles ?? []).map(({ id, title }) => ({ value: String(id), label: title }));

  async function save(form: FormValues) {
    const values = inputs.flatMap(({ item }): MeasurementValueInput[] => {
      const value = form[item.id];
      if (!value) return [];
      const memo = (form.hasMemos === YES && form[`${MEMO}${item.id}`]) || null;
      return [{ measurementItemId: item.id, value: toBackend(item.inputType, value), memo }];
    });
    const recordedAt = toOffset(form.at);
    if (measurement) {
      // 画面に出していない項目の値は、そのまま残す
      const kept = measurement.values
        .filter(({ measurementItemId }) => hidden.includes(measurementItemId))
        .map(({ measurementItemId, value, memo }) => ({ measurementItemId, value, memo }));
      await act(UPDATE, { id: measurement.record.id, values: [...values, ...kept], recordedAt });
    } else {
      await act(SAVE, { patientId, input: { measurementCategoryId: category.id, recordedAt, values } });
    }
    onClose();
  }

  return (
    <>
      <FormDialog
        open
        wide
        onOpenChange={(open) => !open && onClose()}
        title={measurement ? `${category.name}を直す` : `${category.name}を入力`}
        description={measurement && describe(measurement)}
        fields={[
          { name: "at", label: "記録日時", type: "datetime-local", required: true, width: "half" },
          { name: "hasMemos", label: "項目ごとのメモを書く", type: "check", width: "half" },
          ...inputs.flatMap((input): FormField[] => [
            fieldOf(input, fileOptions),
            {
              name: `${MEMO}${input.item.id}`,
              label: `${input.item.name}のメモ`,
              maxLength: 500,
              width: "half",
              when: (values) => values.hasMemos === YES,
            },
          ]),
        ]}
        initial={measurement ? initialOf(measurement, items) : { at: now }}
        note={(values) => (
          <div className="flex flex-col gap-2 empty:hidden">
            <Judgement items={items} values={values} />
            {measurement?.updatedBy && <Revisions id={measurement.record.id} />}
          </div>
        )}
        onSave={save}
        onDelete={measurement && (() => setIsDeleting(true))}
      />
      <ConfirmDialog
        open={isDeleting}
        onOpenChange={setIsDeleting}
        title="記録を削除しますか"
        description="カレンダーと一覧から消えます。間違えて登録したときだけ使ってください。"
        action="削除する"
        onConfirm={async () => {
          await act(DELETE, { id: measurement!.record.id });
          onClose();
        }}
      />
    </>
  );
}

function describe({ recordedBy, updatedBy, record }: Measurement) {
  const edited = updatedBy && `${updatedBy}が ${formatDateTime(toLocal(record.updatedAt!))} に直した。`;
  return `${recordedBy}が入力。${edited || ""}直す前の内容は、履歴に残ります。`;
}

function fieldOf({ item, options }: SheetItem, files: { value: string; label: string }[]): FormField {
  const field = {
    name: String(item.id),
    label: item.section ? `${item.section}：${item.name}` : item.name,
    placeholder: item.description ?? undefined,
    unit: item.unit ?? undefined,
    required: item.isRequired,
    width: "half",
  } satisfies FormField;
  switch (item.inputType) {
    case "数字":
      return item.acceptsOutOfRange ? { ...field, placeholder: "数字か、Hi か Lo" } : { ...field, type: "number" };
    case "日付":
      return { ...field, type: "date" };
    case "日時":
      return { ...field, type: "datetime-local" };
    case "時刻":
      return { ...field, type: "time" };
    case "単一選択":
      return { ...field, type: "select", options: options.map(({ label }) => label) };
    case "複数選択":
      return { ...field, type: "multi", options: options.map(({ label }) => label), width: undefined };
    case "ファイル":
      return { ...field, type: "search", options: files };
    case "文字":
    case "合計":
      return field;
  }
}

const toBackend = (inputType: SheetItem["item"]["inputType"], value: string) =>
  inputType === "複数選択" ? value.replaceAll(SEPARATOR, "\n") : inputType === "日時" ? toOffset(value) : value;

function initialOf({ record, values }: Measurement, items: SheetItem[]): FormValues {
  const typeOf = (id: number) => items.find(({ item }) => item.id === id)?.item.inputType;
  return {
    at: toLocal(record.recordedAt),
    hasMemos: values.some(({ memo }) => memo) ? YES : "",
    ...Object.fromEntries(
      values.flatMap(({ measurementItemId: id, value, memo }) => [
        [id, typeOf(id) === "日時" ? toLocal(value) : value.replaceAll("\n", SEPARATOR)],
        [`${MEMO}${id}`, memo ?? ""],
      ]),
    ),
  };
}

/** 入力に合わせて、正常範囲から外れた項目と合計を見せる（手順 4） */
function Judgement({ items, values }: { items: SheetItem[]; values: FormValues }) {
  const abnormal = items.flatMap(({ item, normalRange }) => {
    const flag = item.inputType === "数字" && judge(values[item.id] ?? "", normalRange);
    return flag ? [`${item.name} ${flag}`] : [];
  });
  const totals = items.flatMap(({ item: total }) => {
    if (!total.aggregateMethod) return [];
    const scores = items.filter(({ item }) => item.section === total.section).flatMap((i) => scoreOf(i, values));
    if (scores.length === 0) return [];
    return [`${total.name}　${aggregate(total.aggregateMethod, scores).toFixed(total.decimalPlaces ?? 0)}`];
  });
  return (
    <>
      {totals.map((total) => (
        <p key={total} className="font-bold">
          {total}
        </p>
      ))}
      {abnormal.length > 0 && <p className="text-problem">正常範囲の外：{abnormal.join("、")}</p>}
    </>
  );
}

function scoreOf({ item, options }: SheetItem, values: FormValues): number[] {
  const value = values[item.id];
  if (!value) return [];
  if (item.inputType === "数字") return Number.isNaN(Number(value)) ? [] : [Number(value)];
  if (item.inputType !== "単一選択" && item.inputType !== "複数選択") return [];
  const chosen = value.split(SEPARATOR);
  const scores = options.flatMap(({ label, score }) => (chosen.includes(label) && score !== null ? [score] : []));
  return scores.length > 0 ? [scores.reduce((sum, score) => sum + score, 0)] : [];
}

/** 直す前の内容（BR-235） */
function Revisions({ id }: { id: number }) {
  const { data } = useData(REVISIONS, { id });
  return (
    data && (
      <section aria-label="変更の履歴">
        <h3 className="mb-1 font-bold">変更の履歴</h3>
        <ul className="divide-y rounded-lg bg-muted px-4 py-1">
          {data.measurementRevisions.map(({ editedBy, revision }) => (
            <li key={revision.id} className="py-2">
              {editedBy}　{formatDateTime(toLocal(revision.editedAt))} に変更。直す前：
              <span className="block whitespace-pre-line text-muted-foreground">{revision.content}</span>
            </li>
          ))}
        </ul>
      </section>
    )
  );
}

"use client";

import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { nextId, useFakeStore } from "@/fake/store";
import type { MeasurementItem, MeasurementRecord, Patient } from "@/fake/types";
import { formatDateTime } from "@/lib/format";
import { isAdultOn, judge, totalScore, visibleItems } from "./judge";

const MEMO = "memo-";

/** 数値と評価の入力（UC-030 の手順 3～6）。record を渡すと直す（A5、A6） */
export function MeasurementDialog({
  patient,
  category,
  record,
  onClose,
}: {
  patient: Patient;
  category: string;
  record?: MeasurementRecord;
  onClose: () => void;
}) {
  const { data, update } = useFakeStore();
  const [isDeleting, setIsDeleting] = useState(false);
  const isAdult = isAdultOn(patient, data.now);
  const items = visibleItems(data, patient, category);
  // 廃止した項目は、前の記録でも変えられない（BR-070）
  const inputs = items.filter((item) => item.inputType !== "合計" && !item.isRetired);

  function save({ at, note, hasMemos, ...rest }: FormValues) {
    const entries = Object.entries(rest);
    const values = Object.fromEntries(entries.filter(([name]) => !name.startsWith(MEMO)));
    const memos = Object.fromEntries(
      entries
        .filter(([name, memo]) => name.startsWith(MEMO) && memo)
        .map(([name, memo]) => [name.slice(MEMO.length), memo]),
    );
    const entered = { at, note: note || undefined, memos: hasMemos === YES ? memos : undefined };
    update((d) => ({
      measurements: record
        ? d.measurements.map((m) =>
            m.id === record.id
              ? {
                  ...m,
                  ...entered,
                  // 画面に出していない項目の値は、そのまま残す
                  values: { ...m.values, ...values },
                  revisions: [
                    ...(m.revisions ?? []),
                    { at: m.at, values: m.values, note: m.note, editedBy: d.currentStaff, editedAt: d.now },
                  ],
                }
              : m,
          )
        : [
            ...d.measurements,
            { ...entered, id: nextId(d.measurements), patientId: patient.id, category, by: d.currentStaff, values },
          ],
    }));
    onClose();
  }

  return (
    <>
      <FormDialog
        open
        wide
        onOpenChange={(open) => !open && onClose()}
        title={record ? `${category}を直す` : `${category}を入力`}
        description={record && `${record.by}が入力。直す前の内容は、履歴に残ります。`}
        fields={[
          { name: "at", label: "記録日時", type: "datetime-local", required: true, width: "half" },
          { name: "hasMemos", label: "項目ごとのメモを書く", type: "check", width: "half" },
          ...inputs.flatMap((item): FormField[] => [
            {
              name: item.id,
              label: item.name,
              type:
                item.inputType === "単一選択"
                  ? "select"
                  : item.inputType === "数字" && !item.allowsHiLo
                    ? "number"
                    : "text",
              placeholder: item.allowsHiLo ? "数字か、Hi か Lo" : undefined,
              options: item.options?.map((option) => option.label),
              unit: item.unit,
              width: "half",
            },
            {
              name: `${MEMO}${item.id}`,
              label: `${item.name}のメモ`,
              maxLength: 500,
              width: "half",
              when: (values) => values.hasMemos === YES,
            },
          ]),
          { name: "note", label: "備考" },
        ]}
        initial={
          record
            ? {
                at: record.at,
                note: record.note ?? "",
                hasMemos: record.memos ? YES : "",
                ...record.values,
                ...Object.fromEntries(Object.entries(record.memos ?? {}).map(([id, memo]) => [`${MEMO}${id}`, memo])),
              }
            : { at: data.now }
        }
        validate={(values) => ({
          at: !inputs.some((item) => values[item.id])
            ? "一つ以上の項目を入れてください。"
            : values.at > data.now
              ? "未来の日時は記録できません。"
              : undefined,
          ...Object.fromEntries(
            inputs
              .filter((item) => item.allowsHiLo && !/^(\d*|Hi|Lo)$/.test(values[item.id] ?? ""))
              .map((item) => [item.id, "数字か、Hi か Lo を入れてください。"]),
          ),
        })}
        note={(values) => {
          const abnormal = inputs.flatMap((item) => {
            const judgement = judge(item, values[item.id], isAdult);
            return judgement ? [`${item.name} ${judgement}`] : [];
          });
          return (
            <div className="flex flex-col gap-2">
              {items.some((item) => item.inputType === "合計") && (
                <p className="font-bold">合計　{totalScore(items, values)}点</p>
              )}
              {abnormal.length > 0 && <p className="text-problem">正常範囲の外：{abnormal.join("、")}</p>}
              {record?.revisions?.length ? <Revisions record={record} items={items} /> : null}
            </div>
          );
        }}
        onSave={save}
        onDelete={record && (() => setIsDeleting(true))}
      />
      <ConfirmDialog
        open={isDeleting}
        onOpenChange={setIsDeleting}
        title="記録を削除しますか"
        description="カレンダーと一覧から消えます。間違えて登録したときだけ使ってください。"
        action="削除する"
        onConfirm={() => {
          update((d) => ({
            measurements: d.measurements.map((m) => (m.id === record?.id ? { ...m, isDeleted: true } : m)),
          }));
          onClose();
        }}
      />
    </>
  );
}

/** 直す前の内容（BR-235） */
function Revisions({ record, items }: { record: MeasurementRecord; items: MeasurementItem[] }) {
  return (
    <section aria-label="変更の履歴">
      <h3 className="mb-1 font-bold">変更の履歴</h3>
      <ul className="divide-y rounded-lg bg-muted px-4 py-1">
        {record.revisions!.toReversed().map((revision) => (
          <li key={revision.editedAt} className="py-2">
            {revision.editedBy}　{formatDateTime(revision.editedAt)} に変更
            <span className="block text-muted-foreground">
              直す前：{formatDateTime(revision.at)}　
              {items
                .filter((item) => revision.values[item.id])
                .map((item) => `${item.name} ${revision.values[item.id]}${item.unit ?? ""}`)
                .join("、")}
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}

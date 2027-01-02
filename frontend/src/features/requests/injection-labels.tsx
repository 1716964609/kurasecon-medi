"use client";

import { Barcode } from "@/components/barcode";
import { PrintDialog } from "@/components/print-dialog";
import { scheduledTimeOf } from "@/features/administration/administration";
import { describeMedicines, describeRp } from "@/features/orders/order-summary";
import { graphql } from "@/gql";
import type { PrintInjectionLabelsMutation } from "@/gql/graphql";
import { formatDate } from "@/lib/format";
import { useAction, useDataList } from "@/lib/query";

const PREVIEW = graphql(`
  query InjectionLabelPreview($patientId: Long!, $date: Date!) {
    labelPreview(kind: "注射ラベル", patientId: $patientId, date: $date) {
      isAlreadyPrinted
      task {
        task {
          id
        }
      }
    }
  }
`);

const PRINT = graphql(`
  mutation PrintInjectionLabels($patientId: Long!, $date: Date!, $taskIds: [Long!]!) {
    printLabels(kind: "注射ラベル", patientId: $patientId, date: $date, taskIds: $taskIds) {
      label {
        id
        code
      }
      patient {
        ...RequestPatient
      }
      task {
        wardName
        roomName
        task {
          ...TaskFields
        }
        rp {
          ...RpFields
        }
      }
    }
  }
`);

export type LabelSheet = PrintInjectionLabelsMutation["printLabels"][number];

/** 使えるラベルをもう印刷した投与の番号。オーダーを直すと、前のラベルは使えなくなる（BR-122） */
export function usePrintedTasks(patientIds: number[], date: string): Set<number> {
  const variables = [...new Set(patientIds)].map((patientId) => ({ patientId, date }));
  const { data } = useDataList(PREVIEW, variables);
  const printed = data?.flatMap(({ labelPreview }) => labelPreview.filter((sheet) => sheet.isAlreadyPrinted));
  return new Set(printed?.flatMap(({ task }) => task?.task.id ?? []));
}

/** ラベルは患者ごとに作る */
export function usePrintLabels() {
  const act = useAction();
  return async (tasks: { patientId: number; taskId: number }[], date: string): Promise<LabelSheet[]> => {
    const sheets: LabelSheet[] = [];
    for (const patientId of new Set(tasks.map((task) => task.patientId))) {
      const taskIds = tasks.filter((task) => task.patientId === patientId).map(({ taskId }) => taskId);
      const { printLabels } = await act(PRINT, { patientId, date, taskIds });
      sheets.push(...printLabels);
    }
    return sheets;
  };
}

/** D18 のうち、注射ラベル。投与 1 回ごとに 1 枚（UC-048） */
export function LabelPrintDialog({ sheets, onClose }: { sheets: LabelSheet[]; onClose: () => void }) {
  return (
    <PrintDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="注射ラベルのプレビュー"
      fileName={["注射ラベル", ...new Set(sheets.map(({ patient }) => patient.patientNumber))]}
      pages={sheets.map((sheet) => (
        <Label key={sheet.label!.id} sheet={sheet} />
      ))}
    />
  );
}

function Label({ sheet: { patient, task, label } }: { sheet: LabelSheet }) {
  const { rp } = task!;
  return (
    <div className="m-auto flex w-full flex-col items-center gap-3 border-2 border-black px-6 py-5">
      <p className="self-start text-xl font-bold">{patient.name} 様</p>
      <p className="self-start text-sm">
        {patient.patientNumber}　{[task!.wardName, task!.roomName].filter(Boolean).join(" ") || "外来"}　
        {formatDate(task!.task.scheduledDate)} {scheduledTimeOf(task!.task)}
      </p>
      <p className="self-start text-lg font-bold">{describeMedicines(rp!)}</p>
      <p className="self-start text-sm">
        Rp {rp!.rp.rpNumber}　{describeRp(rp!)}
      </p>
      <Barcode value={label!.code} />
    </div>
  );
}

import { graphql } from "@/gql";
import { execute } from "@/lib/api";
import type { Dose } from "./administration";

const PRINT_CODE = graphql(`
  mutation PrintCode($kind: BarcodeLabelKind!, $patientId: Long!, $date: Date!, $taskIds: [Long!]) {
    printLabels(kind: $kind, patientId: $patientId, date: $date, taskIds: $taskIds) {
      label {
        code
      }
    }
  }
`);

/** バーコードリーダーがないときの代わり。正しいラベルを 1 枚作り、その番号を読んだことにする（C-003） */
export async function readInsteadOfReader(
  kind: "リストバンド" | "注射ラベル",
  patientId: number,
  { id, scheduledDate }: Dose["task"],
) {
  const taskIds = kind === "注射ラベル" ? [id] : null;
  const { printLabels } = await execute(PRINT_CODE, { kind, patientId, date: scheduledDate, taskIds });
  return printLabels[0].label!.code;
}

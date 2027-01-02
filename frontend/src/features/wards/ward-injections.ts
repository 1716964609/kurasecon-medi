import { graphql } from "@/gql";
import { execute } from "@/lib/api";
import { useData } from "@/lib/query";

const WARD_TASKS = graphql(`
  query WardTasks($wardId: Long!, $date: Date!) {
    scheduledTasks(wardId: $wardId, from: $date) {
      status
      isOverdue
      performerName
      roomName
      patient {
        id
        patientNumber
        name
      }
      alerts {
        ...PatientAlerts
      }
      task {
        ...TaskFields
      }
      rp {
        ...RpFields
      }
      record {
        ...AdministrationFields
      }
    }
  }
`);

const PATIENT_BY_WRISTBAND = graphql(`
  query PatientByWristband($code: String!) {
    patientByWristband(code: $code) {
      patient {
        id
        name
      }
    }
  }
`);

/** リストバンドの番号から、患者を引く（BR-127） */
export const findByWristband = async (code: string) =>
  (await execute(PATIENT_BY_WRISTBAND, { code: code.trim() })).patientByWristband.patient;

/** 病棟の、その日の注射。予定の早い順。ほかの職員の実施も映す */
export function useWardInjections(wardId: number | undefined, date: string) {
  const { data, ...query } = useData(
    WARD_TASKS,
    { wardId: wardId ?? 0, date },
    { enabled: wardId !== undefined, pollSeconds: 30 },
  );
  const rows = data?.scheduledTasks
    .flatMap(({ rp, ...item }) => (rp ? [{ ...item, rp, id: String(item.task.id) }] : []))
    .sort((a, b) => (a.task.scheduledTime ?? "").localeCompare(b.task.scheduledTime ?? "") || a.task.id - b.task.id);
  return { ...query, data: rows };
}

export type WardInjection = NonNullable<ReturnType<typeof useWardInjections>["data"]>[number];
/** まだ投与していない */
export const isRemaining = ({ status }: Pick<WardInjection, "status">) =>
  status === "未投与" || status === "予定日超過";

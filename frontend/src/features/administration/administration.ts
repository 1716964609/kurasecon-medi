import { graphql } from "@/gql";
import type { AdministrationFieldsFragment, PatientCalendarQuery, TaskFieldsFragment } from "@/gql/graphql";
import { formatTime } from "@/lib/format";

graphql(`
  fragment TaskFields on Task {
    id
    orderId
    scheduledDate
    scheduledTime
    timing
  }
`);

graphql(`
  fragment AdministrationFields on AdministrationRecord {
    performedAt
    verifiedByBarcode
    comment
  }
`);

type TaskStatus = PatientCalendarQuery["patientCalendar"]["rows"][number]["doses"][number]["status"];

/** 投与の 1 回分。カレンダーと病棟の一覧で、同じ形にして扱う */
export type Dose = {
  task: TaskFieldsFragment;
  status: TaskStatus;
  /** 実施またはスキップの記録。取り消したら空になる */
  record: AdministrationFieldsFragment | null;
  performerName: string | null;
};

export const TASK_STATUS_VARIANT = {
  未投与: "secondary",
  予定日超過: "problem",
  実施済: "done",
  スキップ: "outline",
} as const;

/** 予定の時刻。時刻がなければ「朝」などの時点 */
export const scheduledTimeOf = ({ scheduledDate, scheduledTime, timing }: TaskFieldsFragment) =>
  scheduledTime ? formatTime(`${scheduledDate}T${scheduledTime}`) : (timing ?? "時刻なし");

import { orders } from "./orders";
import { expandTasks } from "./tasks";
import type {
  AdministrationEvent,
  AdministrationTask,
  Hospitalization,
  NursingNeedAssessment,
  Room,
  Ward,
} from "./types";

const wards: Ward[] = [
  { id: "1", name: "3階病棟", type: "一般", isDpc: true },
  { id: "2", name: "4階病棟", type: "療養", isDpc: false },
];

const room = (id: string, wardId: string, name: string, beds: number, extraCharge = 0): Room => ({
  id,
  wardId,
  name,
  beds,
  extraCharge,
});

const rooms: Room[] = [
  room("1", "1", "301", 4),
  room("2", "1", "302", 4),
  { ...room("3", "1", "303", 1, 5500), memo: "シャワーは修理中（3/15 まで）" },
  room("4", "1", "304", 1, 5500),
  room("5", "2", "401", 4),
  room("6", "2", "402", 4),
];

const hospitalization = (
  values: Pick<Hospitalization, "id" | "patientId" | "status" | "department" | "doctor"> & Partial<Hospitalization>,
): Hospitalization => ({ countedFrom: values.admittedOn, moves: [], outsideVisits: [], ...values });

const hospitalizations: Hospitalization[] = [
  hospitalization({
    id: "1",
    patientId: "11",
    status: "入院中",
    admittedOn: "2027-02-22",
    roomId: "3",
    bed: 1,
    department: "内科",
    doctor: "見本 次郎",
    admittedFrom: "自宅",
  }),
  hospitalization({
    id: "2",
    patientId: "12",
    status: "入院中",
    admittedOn: "2027-03-07",
    roomId: "1",
    bed: 1,
    department: "整形外科",
    doctor: "架空 あゆみ",
    admittedFrom: "自宅",
    isEmergency: true,
  }),
  hospitalization({
    id: "3",
    patientId: "13",
    status: "入院中",
    admittedOn: "2027-03-04",
    roomId: "1",
    bed: 2,
    department: "内科",
    doctor: "見本 次郎",
    admittedFrom: "自宅",
    isEmergency: true,
  }),
  hospitalization({
    id: "4",
    patientId: "14",
    status: "退院予定",
    admittedOn: "2027-03-01",
    dischargedOn: "2027-03-09",
    roomId: "1",
    bed: 3,
    department: "内科",
    doctor: "見本 次郎",
    admittedFrom: "自宅",
  }),
  hospitalization({
    id: "5",
    patientId: "15",
    status: "入院予定",
    admittedOn: "2027-03-10",
    roomId: "2",
    bed: 1,
    department: "整形外科",
    doctor: "架空 あゆみ",
    admittedFrom: "他の病院",
  }),
  hospitalization({
    id: "6",
    patientId: "16",
    status: "入院中",
    admittedOn: "2026-12-15",
    roomId: "5",
    bed: 1,
    department: "内科",
    doctor: "見本 次郎",
    admittedFrom: "介護施設",
  }),
  hospitalization({
    id: "7",
    patientId: "17",
    status: "入院中",
    admittedOn: "2027-01-20",
    roomId: "5",
    bed: 2,
    department: "内科",
    doctor: "見本 次郎",
    admittedFrom: "他の病院",
    moves: [{ id: "1", kind: "転棟・転室", on: "2027-03-10", roomId: "6", bed: 1, isCompleted: false }],
  }),
  hospitalization({
    id: "8",
    patientId: "9",
    status: "退院済",
    admittedOn: "2027-01-05",
    dischargedOn: "2027-01-31",
    roomId: "2",
    bed: 2,
    department: "内科",
    doctor: "見本 次郎",
    admittedFrom: "自宅",
    dischargedTo: "自宅",
  }),
];

const NURSE = "例示 ゆき";
const DAY = "2027-03-09";

/** 見本の「今」より前の投与は、書いてあるもの以外を実施済にする */
const EXCEPTIONS: Record<string, Partial<AdministrationTask> | null> = {
  // 入院は 3 月 4 日の午後なので、朝の分はない
  "21-2027-03-04T09:00": null,
  // コストカレンダーの「実施の記録がありません」と同じ回
  "21-2027-03-05T21:00": { status: "予定日超過" },
  "21-2027-03-07T21:00": {
    status: "スキップ",
    by: NURSE,
    performedAt: "2027-03-07T21:20",
    note: "針が抜けたため。医師の指示で、翌朝に入れ直す。",
  },
  "22-2027-03-09T10:00": { status: "予定日超過" },
  "28-2027-03-09T09:00": { status: "予定日超過" },
};

const tasks: AdministrationTask[] = orders
  .filter((order) => order.status === "有効")
  .flatMap((order) => expandTasks(order, DAY))
  .flatMap((task) => {
    const exception = EXCEPTIONS[task.id];
    if (exception === null) return [];
    if (exception) return [{ ...task, ...exception }];
    if (task.scheduledAt > `${DAY}T10:30`) return [task];
    const performedAt = `${task.scheduledAt.slice(0, 14)}04`;
    return [{ ...task, status: "実施済" as const, by: NURSE, performedAt, isVerified: true }];
  });

/** 記録のある投与から、実施の履歴を作る */
const administrationEvents: AdministrationEvent[] = tasks
  .filter((task) => task.status === "実施済" || task.status === "スキップ")
  .map((task, index) => ({
    id: String(index + 1),
    orderId: task.orderId,
    scheduledAt: task.scheduledAt,
    action: task.status === "スキップ" ? "スキップ" : "実施",
    by: task.by!,
    at: task.performedAt!,
    note: task.note,
  }));

const assessment = (
  id: string,
  hospitalizationId: string,
  date: string,
  aScore: number,
  cScore: number,
  bScores: Record<string, number>,
): NursingNeedAssessment => ({ id, hospitalizationId, date, aScore, cScore, bScores, by: NURSE });

const assessments: NursingNeedAssessment[] = [
  assessment("1", "1", "2027-03-07", 1, 0, {
    寝返り: 0,
    移乗: 1,
    口腔清潔: 1,
    食事摂取: 0,
    衣服の着脱: 1,
    指示が通じる: 0,
    危険行動: 0,
  }),
  assessment("2", "2", "2027-03-08", 1, 1, {
    寝返り: 2,
    移乗: 2,
    口腔清潔: 1,
    食事摂取: 1,
    衣服の着脱: 2,
    指示が通じる: 0,
    危険行動: 0,
  }),
  assessment("3", "3", "2027-03-08", 3, 0, {
    寝返り: 1,
    移乗: 1,
    口腔清潔: 1,
    食事摂取: 0,
    衣服の着脱: 1,
    指示が通じる: 0,
    危険行動: 0,
  }),
  assessment("4", "4", "2027-03-05", 0, 0, {
    寝返り: 0,
    移乗: 0,
    口腔清潔: 0,
    食事摂取: 0,
    衣服の着脱: 0,
    指示が通じる: 0,
    危険行動: 0,
  }),
];

export const wardData = { wards, rooms, hospitalizations, tasks, administrationEvents, assessments };

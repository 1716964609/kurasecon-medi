import type { ShiftSummary, StaffingReport } from "@/fake/types";
import { daysIn } from "@/fake/cost-calendar";

/** 夜勤がこれより短い人は、夜勤の人数に数えない（UC-053 の A1） */
const MIN_NIGHT_HOURS = 16;
export const NIGHT_LIMIT = 72;

const isNurse = (shift: ShiftSummary) => shift.jobType !== "看護補助者";
export const countsForNight = (shift: ShiftSummary) =>
  isNurse(shift) && !shift.isNightOnly && shift.nightHours >= MIN_NIGHT_HOURS;

/** 看護の配置と夜勤の時間（UC-053 の手順 2、BR-134） */
export function calculateStaffing(report: StaffingReport) {
  const days = daysIn(report.month);
  // 1 日平均患者数は小数点以下を切り上げる
  const patients = Math.ceil(report.averagePatients);
  const required = Math.ceil((patients / report.ratio) * 3);
  const hours = report.shifts.filter(isNurse).reduce((sum, s) => sum + s.dayHours + s.nightHours - s.excludedHours, 0);
  // 1 日看護配置数は、小数点以下第 2 位を切り捨てる
  const placed = Math.floor((hours / (days * 8)) * 10) / 10;
  const nightStaff = report.shifts.filter(countsForNight);
  const nightHours = nightStaff.reduce((sum, s) => sum + s.nightHours, 0);
  const averageNight = nightStaff.length ? Math.floor((nightHours / nightStaff.length) * 10) / 10 : 0;
  return { patients, required, placed, averageNight, nightStaff: nightStaff.length };
}

const HEADER = ["氏名", "職種", "日勤の時間", "夜勤の時間", "算入できない時間", "理由", "夜勤専従"];

export function parseShifts(csv: string): ShiftSummary[] {
  const lines = csv
    .replace(/^\uFEFF/, "")
    .split(/\r?\n/)
    .filter((line) => line.trim() !== "")
    .map((line) => line.split(",").map((cell) => cell.replace(/^"|"$/g, "").trim()));
  if (lines.length < 2 || HEADER.some((name, index) => lines[0][index] !== name)) {
    throw new Error(`1 行目は「${HEADER.join("、")}」にしてください。`);
  }
  return lines.slice(1).map((cells, index) => {
    const [name, jobType, day, night, excluded, reason, nightOnly] = cells;
    if (
      !["看護師", "准看護師", "看護補助者"].includes(jobType) ||
      [day, night, excluded].some((v) => Number.isNaN(Number(v)))
    ) {
      throw new Error(`${index + 2} 行目の職種か時間が正しくありません。`);
    }
    return {
      id: String(index + 1),
      name,
      jobType: jobType as ShiftSummary["jobType"],
      dayHours: Number(day),
      nightHours: Number(night),
      excludedHours: Number(excluded),
      excludedReason: reason || undefined,
      isNightOnly: nightOnly === "はい",
    };
  });
}

/** 見本の勤務表 */
export const SAMPLE_CSV = [
  HEADER.join(","),
  "例示 ゆき,看護師,88,80,8,有給休暇,",
  "仮名 まゆ,看護師,96,72,0,,",
  "架空 とも,看護師,80,80,4,委員会,",
  "試験 りさ,看護師,104,64,0,,",
  "見本 かな,准看護師,96,72,0,,",
  "例題 のぞみ,看護師,152,8,0,,",
  "仮名 しょう,看護師,0,144,0,,はい",
  "架空 みな,看護補助者,120,32,0,,",
].join("\r\n");

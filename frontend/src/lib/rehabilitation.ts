import { addDays } from "./format";

// リハビリの加算の期限（BR-104、BR-259～262）。点数は docs/score-references.md の第 6 節。

export const ACUTE_STATES: Record<string, string> = {
  ア: "日常生活の能力が相当に低下している（BI が 10 点以下）",
  イ: "重度の認知症で介助が必要（自立度がランク M 以上）",
  ウ: "特別な管理が必要な処置を受けている",
  エ: "感染対策が特に必要な感染症、またはその疑い",
};

/** REHABILITATION_ACUTE_PERIOD。state の 1 文字目が記号 */
type AcutePeriod = { state?: string; startedOn?: string; endedOn?: string; isSuspected?: string };
type RehabilitationValues = Record<string, string>;

/** 起算日が「7 日目か治療開始日の早いほう」になる区分 */
const COUNTS_FROM_SEVENTH_DAY = ["心大血管", "呼吸器"];

const earlier = (a: string, b: string) => (a < b ? a : b);

/** 加算の起算日。起算日は 1 日目として数える */
export function additionBase(v: RehabilitationValues): string | undefined {
  if (v.additionTarget !== "対象" || !v.additionFrom) return undefined;
  if (!COUNTS_FROM_SEVENTH_DAY.includes(v.category)) return v.additionFrom;
  const seventhDay = addDays(v.additionFrom, 6);
  return v.countedFromKind === "治療開始日" && v.countedFrom ? earlier(seventhDay, v.countedFrom) : seventhDay;
}

export const parseAcutePeriods = (value: string | undefined): AcutePeriod[] => (value ? JSON.parse(value) : []);

// 見本の期間に入る祝日
const NATIONAL_HOLIDAYS = ["2027-01-01", "2027-01-11", "2027-02-11", "2027-02-23", "2027-03-21", "2027-03-22"];

function isHoliday(date: string) {
  const monthDay = date.slice(5);
  return (
    [0, 6].includes(new Date(`${date}T00:00:00Z`).getUTCDay()) ||
    NATIONAL_HOLIDAYS.includes(date) ||
    ["12-29", "12-30", "12-31", "01-02", "01-03"].includes(monthDay)
  );
}

/** 期限の最後の日。早期だけは入院日から数える。転院なら、前の病院に入院した日を入れる */
export function additionLimits(v: RehabilitationValues) {
  const base = additionBase(v);
  if (!base || !v.earlyFrom) return undefined;
  return {
    base,
    early: addDays(v.earlyFrom, 13),
    initialAndAcute: addDays(base, 13),
    holiday: addDays(base, 29),
  };
}

/** その日の 1 単位に付く加算。四つは同時に付く */
export function additionsOn(v: RehabilitationValues, date: string) {
  const limits = additionLimits(v);
  if (!limits) return [];
  const { base, early, initialAndAcute, holiday } = limits;
  const isAcute = parseAcutePeriods(v.acutePeriods).some(
    ({ startedOn = "", endedOn, isSuspected }) =>
      date >= startedOn && (isSuspected ? date === startedOn : !endedOn || date <= endedOn),
  );
  return [
    date <= early && {
      name: "早期リハ加算",
      points: date <= addDays(v.earlyFrom, 2) ? 60 : 25,
    },
    date >= base && date <= initialAndAcute && { name: "初期加算", points: 45 },
    date >= base && date <= initialAndAcute && isAcute && { name: "急性期リハ加算", points: 50 },
    date >= base && date <= holiday && isHoliday(date) && { name: "休日リハ加算", points: 25 },
  ].filter((addition) => !!addition);
}

const WEEKDAYS = ["日", "月", "火", "水", "木", "金", "土"];

/** 2027-03-09T09:05 → 9:05 */
export function formatTime(dateTime: string) {
  const [hour, minute] = dateTime.slice(11, 16).split(":");
  return `${Number(hour)}:${minute}`;
}

/** 2027-03-09 → 2027/03/09(火) */
export function formatDate(date: string) {
  const [year, month, day] = date.slice(0, 10).split("-").map(Number);
  const weekday = WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()];
  return `${date.slice(0, 10).replaceAll("-", "/")}(${weekday})`;
}

/** 満年齢の年、月、日。誕生日の前日に 1 歳増える（BR-027） */
function agePartsOn(birthDate: string, date: string) {
  const end = addDays(date, 1);
  const monthsBetween =
    (Number(end.slice(0, 4)) - Number(birthDate.slice(0, 4))) * 12 +
    Number(end.slice(5, 7)) -
    Number(birthDate.slice(5, 7));
  const months = end.slice(8, 10) < birthDate.slice(8, 10) ? monthsBetween - 1 : monthsBetween;
  return { years: Math.floor(months / 12), months: months % 12, days: daysBetween(addMonths(birthDate, months), end) };
}

export const ageOn = (birthDate: string, date: string) => agePartsOn(birthDate, date).years;

/** 1 歳未満は日まで、19 歳までは月まで、20 歳からは歳だけを出す（BR-027） */
export function formatAge(birthDate: string | null, date: string) {
  if (!birthDate) return "年齢不明";
  const { years, months, days } = agePartsOn(birthDate, date);
  if (years >= 20) return `${years}歳`;
  if (years >= 1) return `${years}歳${months}か月`;
  return `${months}か月${Math.max(days - 1, 0)}日`;
}

export function daysBetween(from: string, to: string) {
  return (Date.parse(to.slice(0, 10)) - Date.parse(from.slice(0, 10))) / 86_400_000;
}

export function minutesBetween(from: string, to: string) {
  return Math.floor((Date.parse(`${to}:00Z`) - Date.parse(`${from}:00Z`)) / 60_000);
}

/** 2027-03-09T09:24 → 27/03/09(火) 9:24 */
export function formatDateTime(dateTime: string) {
  return `${formatDate(dateTime).slice(2)} ${formatTime(dateTime)}`;
}

/** 2027-03-09T10:30 と 3 → 2027-03-12 */
export function addDays(date: string, days: number) {
  const next = new Date(`${date.slice(0, 10)}T00:00:00Z`);
  next.setUTCDate(next.getUTCDate() + days);
  return next.toISOString().slice(0, 10);
}

/** 2027-01-31 と 1 → 2027-02-28。月の終わりを超えない */
export function addMonths(date: string, months: number) {
  const [year, month, day] = date.slice(0, 10).split("-").map(Number);
  const lastDay = new Date(Date.UTC(year, month - 1 + months + 1, 0)).getUTCDate();
  return new Date(Date.UTC(year, month - 1 + months, Math.min(day, lastDay))).toISOString().slice(0, 10);
}

/** 2027-03 → 2027年3月 */
export function formatMonth(month: string) {
  return `${month.slice(0, 4)}年${Number(month.slice(5, 7))}月`;
}

/** 2027-03-09 → 27/03/09 */
export function formatShortDate(date: string) {
  return date.slice(2, 10).replaceAll("-", "/");
}

/** 2027-03-09T09:24+09:00 → 2027-03-09T09:24。入力欄に入れる形 */
export const toLocal = (dateTime: string) => dateTime.slice(0, 16);

/** 2027-03-09T09:24 → 2027-03-09T09:24+09:00。入力は、いつも日本時間とみなす */
export const toOffset = (local: string) => `${local.slice(0, 16)}+09:00`;

/** 2026-04-01 と 2027-03-31 → 26/04/01～27/03/31。決まっていない側は空ける */
export const formatPeriod = (from: string | null, to: string | null) =>
  `${from ? formatShortDate(from) : ""}～${to ? formatShortDate(to) : ""}`;

/** 期間のある記録が、その日に使えるか。両端を含む */
export const isActiveOn = (date: string, from: string | null, to: string | null) =>
  (!from || from <= date) && (!to || to >= date);

/** 告示の名前は英数字が全角なので、画面では半角にする。例：（１、５００ｃｍ） → （1,500cm） */
export const toHalfWidth = (text: string) =>
  text.replace(/[０-９Ａ-Ｚａ-ｚ]/g, (letter) => letter.normalize("NFKC")).replace(/(\d)、(?=\d{3}(?!\d))/g, "$1,");

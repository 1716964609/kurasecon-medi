/** 画面の番号と URL。番号は docs/screens.md のもの。[] の部分は何でもよい */
export const SCREENS: { id: string; name: string; path: string }[] = [
  { id: "S03", name: "外来受付", path: "/reception" },
  { id: "S04", name: "診察", path: "/sessions/[]" },
  { id: "S05", name: "患者一覧", path: "/patients" },
  { id: "S06", name: "記録", path: "/patients/[]/records" },
  { id: "S07", name: "データ", path: "/patients/[]/data" },
  { id: "S08", name: "疾患", path: "/patients/[]/diseases" },
  { id: "S09", name: "患者のオーダー", path: "/patients/[]/orders" },
  { id: "S10", name: "患者の会計", path: "/patients/[]/billing" },
  { id: "S11", name: "個人", path: "/patients/[]/profile" },
  { id: "S12", name: "ファイル", path: "/patients/[]/files" },
  { id: "S41", name: "患者の交通事故", path: "/patients/[]/accidents" },
  { id: "S13", name: "病棟", path: "/wards" },
  { id: "S14", name: "バイタルの一括入力", path: "/wards/[]/vitals" },
  { id: "S15", name: "注射の実施", path: "/wards/[]/injections" },
  { id: "S16", name: "看護必要度", path: "/wards/[]/nursing-need" },
  { id: "S17", name: "オーダー", path: "/requests" },
  { id: "S18", name: "外来会計", path: "/billing/outpatient/[]" },
  { id: "S19", name: "入院計算", path: "/billing/inpatient" },
  { id: "S20", name: "コストカレンダー", path: "/billing/inpatient/[]/[]" },
  { id: "S21", name: "請求書と領収", path: "/billing/invoices" },
  { id: "S40", name: "交通事故", path: "/billing/accidents" },
  { id: "S22", name: "レセプト一覧", path: "/claims" },
  { id: "S23", name: "請求ファイル", path: "/claims/files" },
  { id: "S24", name: "返戻", path: "/claims/returns" },
  { id: "S25", name: "審査支払機関の通知", path: "/claims/notices" },
  { id: "S42", name: "保険会社への請求", path: "/claims/insurers" },
  { id: "S44", name: "算定ナビ", path: "/claims/hints" },
  { id: "S26", name: "施設基準", path: "/facility-standards" },
  { id: "S27", name: "様式9", path: "/facility-standards/form-9" },
  { id: "S28", name: "施設", path: "/settings/facility" },
  { id: "S29", name: "ユーザーと権限", path: "/settings/users" },
  { id: "S30", name: "国のマスター", path: "/settings/national-masters" },
  { id: "S31", name: "算定ルール", path: "/settings/calculation-rules" },
  { id: "S32", name: "自己負担と公費", path: "/settings/copayment" },
  { id: "S43", name: "労災と自賠責の基準", path: "/settings/accident-standards" },
  { id: "S33", name: "院内マスター", path: "/settings/masters" },
  { id: "S34", name: "検査項目", path: "/settings/lab-tests" },
  { id: "S35", name: "セットとテンプレート", path: "/settings/sets" },
  { id: "S36", name: "定期処方の締切", path: "/settings/prescription-schedules" },
  { id: "S37", name: "記録とデータの項目", path: "/settings/records" },
  { id: "S47", name: "説明文書", path: "/settings/explanation-forms" },
  { id: "S38", name: "シミュレーター", path: "/simulators" },
];

const isAt = (path: string, pathname: string) => {
  const [expected, actual] = [path.split("/"), pathname.split("/")];
  return expected.length === actual.length && expected.every((part, index) => part === "[]" || part === actual[index]);
};

export const screenAt = (pathname: string) => SCREENS.find((screen) => isAt(screen.path, pathname));

/** 患者や病棟を選ばなくても、そのまま開ける画面 */
export const openableScreen = (ids: string[]) =>
  SCREENS.find((screen) => ids.includes(screen.id) && !screen.path.includes("[]"));

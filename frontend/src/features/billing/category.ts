import type { Choice } from "@/components/form";

/** 診療識別。レセプトの区分の番号 */
const CATEGORIES: Record<string, string> = {
  11: "初診",
  12: "再診",
  13: "医学管理",
  14: "在宅",
  21: "内服",
  22: "屯服",
  23: "外用",
  24: "調剤",
  25: "処方",
  26: "麻毒",
  27: "調基",
  31: "皮下・筋肉内注射",
  32: "静脈内注射",
  33: "その他の注射",
  40: "処置",
  50: "手術",
  54: "麻酔",
  60: "検査・病理",
  70: "画像診断",
  80: "その他",
  90: "入院基本料",
  92: "特定入院料",
  97: "食事",
};

/** 保険外の費用の診療識別 */
export const NON_INSURED = "自費";
/** 食事の診療識別。点数を持たない */
export const MEAL = "97";

export const categoryLabel = (code: string) => [code, CATEGORIES[code]].filter(Boolean).join(" ");

export const CATEGORY_CHOICES: Choice[] = Object.keys(CATEGORIES).map((value) => ({
  value,
  label: categoryLabel(value),
}));

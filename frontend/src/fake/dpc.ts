import type { DpcClassification, DpcCoding } from "./types";

// 分類番号、日数、点数はすべて見本
const dpcClassifications: DpcClassification[] = [
  { code: "見本 040080", name: "肺炎", icd10: "J18", days: [6, 12, 30], points: [3000, 2200, 1900] },
  { code: "見本 050130", name: "心不全", icd10: "I50", days: [8, 16, 30], points: [2900, 2100, 1800] },
  { code: "見本 160800", name: "股関節の骨折", icd10: "S72", days: [12, 25, 60], points: [2700, 1900, 1600] },
  { code: "見本 100070", name: "２型糖尿病", icd10: "E11", days: [6, 11, 30], points: [2600, 1900, 1600] },
];

const dpcCodings: DpcCoding[] = [
  { id: "1", hospitalizationId: "3", code: "見本 040080", status: "暫定", by: "見本 次郎", at: "2027-03-04T16:00" },
  { id: "2", hospitalizationId: "1", code: "見本 050130", status: "暫定", by: "見本 次郎", at: "2027-02-22T15:00" },
];

export const dpcData = { dpcClassifications, dpcCodings };

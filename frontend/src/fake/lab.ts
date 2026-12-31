import type { LabTestItem, LabTestRange, LabTestResult } from "./types";

const both = (range: LabTestRange) => ({ 男: range, 女: range });

const item = (
  name: string,
  group: string,
  resultCategory: string,
  unit: string,
  range: LabTestItem["range"],
  parent?: string,
): LabTestItem => ({ name, group, resultCategory, unit, range, parent });

// 基準値は見本。本物は S34 の検査項目で登録する
export const labTestItems: LabTestItem[] = [
  { name: "血算", group: "血液学" },
  item("白血球", "血液学", "血液学", "/μL", both({ low: 3000, high: 9000 }), "血算"),
  item("ヘモグロビン", "血液学", "血液学", "g/dL", { 男: { low: 13, high: 17 }, 女: { low: 11, high: 15 } }, "血算"),
  item("血小板", "血液学", "血液学", "万/μL", both({ low: 15, high: 35 }), "血算"),
  item("CRP", "生化学", "炎症", "mg/dL", both({ high: 0.3 })),
  item("HbA1c", "生化学", "糖と脂質", "%", both({ low: 4.5, high: 6 })),
  { name: "脂質", group: "生化学" },
  item("LDL コレステロール", "生化学", "糖と脂質", "mg/dL", both({ low: 60, high: 140 }), "脂質"),
  item("HDL コレステロール", "生化学", "糖と脂質", "mg/dL", both({ low: 40 }), "脂質"),
  item("中性脂肪", "生化学", "糖と脂質", "mg/dL", both({ low: 30, high: 150 }), "脂質"),
  { name: "肝機能", group: "生化学" },
  item("AST", "生化学", "肝臓と腎臓", "U/L", both({ low: 10, high: 30 }), "肝機能"),
  item("ALT", "生化学", "肝臓と腎臓", "U/L", both({ low: 5, high: 40 }), "肝機能"),
  { name: "腎機能", group: "生化学" },
  item("尿素窒素", "生化学", "肝臓と腎臓", "mg/dL", both({ low: 8, high: 20 }), "腎機能"),
  item(
    "クレアチニン",
    "生化学",
    "肝臓と腎臓",
    "mg/dL",
    { 男: { low: 0.6, high: 1.1 }, 女: { low: 0.4, high: 0.8 } },
    "腎機能",
  ),
  { name: "血液型", group: "輸血" },
];

const TECHNICIAN = "例題 さとし";

function results(orderId: string, patientId: string, at: string, values: [string, string, ("H" | "L")?][]) {
  return values.map(([name, value, flag], index): LabTestResult => ({
    id: String(Number(orderId) * 100 + index),
    orderId,
    patientId,
    item: name,
    value,
    flag,
    source: "入力",
    by: TECHNICIAN,
    at,
    revisions: [],
  }));
}

export const labData = {
  /** オーダーで選べる項目の名称 */
  labTests: ["血算", "CRP", "HbA1c", "脂質", "肝機能", "腎機能", "血液型"],
  labTestItems,
  labResults: [
    ...results("2", "5", "2027-01-12T15:20", [
      ["HbA1c", "6.1", "H"],
      ["LDL コレステロール", "128"],
      ["HDL コレステロール", "56"],
      ["中性脂肪", "162", "H"],
    ]),
    ...results("34", "13", "2027-03-04T17:10", [
      ["白血球", "14200", "H"],
      ["ヘモグロビン", "13.4"],
      ["血小板", "24.1"],
      ["CRP", "12.8", "H"],
      ["尿素窒素", "21.5", "H"],
      ["クレアチニン", "0.9"],
    ]),
    ...results("41", "13", "2027-03-07T11:40", [
      ["白血球", "8700"],
      ["ヘモグロビン", "12.9", "L"],
      ["血小板", "26.3"],
      ["CRP", "3.1", "H"],
    ]),
  ],
};

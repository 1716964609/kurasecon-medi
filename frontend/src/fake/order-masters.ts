import type { BloodProduct, ImagingDevice, ImagingOption, MealItem } from "./types";

// 照射、食事、輸血のオーダーで選ぶもの。公式の一覧はなく、架空の病院の初期値である
// （docs/score-references.md の第 3 節と第 7 節）。

const withIds = <T>(items: T[]) => items.map((item, index) => ({ id: String(index + 1), ...item }));

const imagingDevices: ImagingDevice[] = withIds([
  { name: "一般撮影", method: "単純撮影", isDigital: true },
  { name: "パノラマ撮影", method: "特殊撮影", isDigital: true },
  { name: "造影撮影", method: "造影剤使用撮影", isDigital: true },
  { name: "乳房撮影", method: "乳房撮影", isDigital: true },
  { name: "透視", method: "透視", isDigital: true },
  { name: "CT", method: "CT", performance: "16 列以上 64 列未満", isDigital: true, facilityNotation: "Ｃ・Ｍ" },
  {
    name: "MRI",
    method: "MRI",
    performance: "1.5 テスラ以上 3 テスラ未満",
    isDigital: true,
    facilityNotation: "Ｃ・Ｍ",
  },
]);

const TRUNK = "頭部・胸部・腹部・脊椎";
const part = (name: string, values: Partial<ImagingOption> = {}): Omit<ImagingOption, "id"> => ({
  kind: "部位",
  name,
  diagnosisClass: TRUNK,
  ...values,
});
const limb = (name: string) => part(name, { diagnosisClass: "その他", hasLaterality: true });

const imagingOptions: ImagingOption[] = withIds<Omit<ImagingOption, "id">>([
  part("頭部"),
  part("副鼻腔"),
  part("耳", { hasLaterality: true }),
  part("頸部"),
  part("頸椎"),
  // 胸部と胸椎を一緒に撮ったときは、枚数をまとめて数える
  part("胸椎", { partGroup: "胸部" }),
  part("腰椎"),
  part("胸部", { partGroup: "胸部" }),
  part("腹部"),
  part("骨盤"),
  part("肩関節", { hasLaterality: true }),
  part("肩甲骨", { hasLaterality: true }),
  part("鎖骨", { hasLaterality: true }),
  part("股関節", { hasLaterality: true }),
  part("乳房", { method: "乳房撮影" }),
  ...["上腕", "肘関節", "前腕", "手関節", "手", "手指", "大腿", "膝関節", "下腿", "足関節", "足", "足趾"].map(limb),
  ...["正面", "側面", "斜位", "軸位", "前屈", "後屈"].map((name) => ({ kind: "方向", name }) as const),
  ...["立位", "座位", "臥位", "吸気", "呼気", "荷重"].map((name) => ({ kind: "条件", name }) as const),
]);

/** 告示に挙げられた治療食だけが、特別食加算の対象になる（BR-263） */
const SPECIAL_DIETS = [
  "腎臓食",
  "肝臓食",
  "糖尿食",
  "胃潰瘍食",
  "貧血食",
  "膵臓食",
  "脂質異常症食",
  "痛風食",
  "てんかん食",
  "フェニールケトン尿症食",
  "楓糖尿症食",
  "ホモシスチン尿症食",
  "ガラクトース血症食",
  "治療乳",
  "無菌食",
  "特別な場合の検査食",
];
const mealItems: MealItem[] = withIds<Omit<MealItem, "id">>([
  ...SPECIAL_DIETS.map((name) => ({ category: "治療食", name, isSpecialDiet: true }) as const),
  { category: "治療食", name: "減塩食" },
  ...["米飯", "軟飯", "全粥", "五分粥", "三分粥", "重湯", "パン"].map((name) => ({ category: "主食", name }) as const),
  ...["常菜", "軟菜", "一口大", "きざみ", "嚥下調整食", "ミキサー食"].map(
    (name) => ({ category: "副食", name }) as const,
  ),
  ...["院内の経管食", "市販の流動食"].map((name) => ({ category: "経管食", name }) as const),
  ...["牛乳", "お茶", "とろみ付きのお茶"].map((name) => ({ category: "飲料", name }) as const),
]);

/** 名前、容量、薬価は見本 */
const bloodProducts: BloodProduct[] = withIds<Omit<BloodProduct, "id">>([
  { name: "見本赤血球液 2単位", kind: "赤血球・全血", unitsPerBag: 2, volume: 280, sourceVolume: 400, price: 18000 },
  { name: "見本血小板 10単位", kind: "血小板", unitsPerBag: 10, volume: 200, sourceVolume: 2000, price: 80000 },
  { name: "見本凍結血漿 2単位", kind: "血漿", unitsPerBag: 2, volume: 240, sourceVolume: 400, price: 18000 },
]);

export const orderMasterData = {
  imagingDevices,
  imagingOptions,
  mealItems,
  bloodProducts,
  /** 造影剤。1 mL の薬価は見本 */
  contrastMedicines: [{ name: "見本造影剤 300", unit: "mL", price: 50 }],
};

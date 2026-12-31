import { addDays } from "@/lib/format";
import { medicinePoints } from "@/lib/money";
import type { FacilityStandard, ImagingMethod, Order, PatientFile } from "./types";
import type { orderMasterData } from "./order-masters";

// 照射と輸血の費用（BR-265～268）。本物はバックエンドが ORDER_COST_RULE から求める。
// 点数は docs/score-references.md の第 4 節と第 5 節の値で、薬価だけが見本である。

export type CostMasters = typeof orderMasterData & {
  facilityStandards: FacilityStandard[];
  patientFiles: PatientFile[];
};
type CostUnit = { code: string; name: string; note?: string; points: number };
type Problem = { orderId: string; severity: "黄" | "青"; message: string };
export type OrderCosts = { units: (CostUnit & { on: string })[]; problems: Problem[] };

type XrayMethod = "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影";
/** 単純撮影の診断は、部位の区分で決まる。撮影は [アナログ, デジタル] */
const XRAY: Record<XrayMethod, { diagnosis?: number; shot: [number, number]; storage: number; isSeries?: boolean }> = {
  単純撮影: { shot: [60, 68], storage: 57 },
  特殊撮影: { diagnosis: 96, shot: [260, 270], storage: 58, isSeries: true },
  造影剤使用撮影: { diagnosis: 72, shot: [144, 154], storage: 66 },
  乳房撮影: { diagnosis: 306, shot: [192, 202], storage: 54, isSeries: true },
};
const PLAIN_DIAGNOSIS = { "頭部・胸部・腹部・脊椎": 85, その他: 43 };
const CONTRAST_INJECTION: Record<string, number> = { 注腸: 360, その他の注入: 120, 嚥下造影: 240, 手技なし: 0 };

/** CT と MRI の点数。最後の行だけは届出が要らない */
export const SCAN_POINTS: Record<"CT" | "MRI", Record<string, number>> = {
  CT: {
    "128 列以上": 1100,
    "64 列以上 128 列未満": 1000,
    "16 列以上 64 列未満": 900,
    "4 列以上 16 列未満": 750,
    その他: 560,
  },
  MRI: { "3 テスラ以上": 1700, "1.5 テスラ以上 3 テスラ未満": 1330, その他: 900 },
};
const SCAN_CONTRAST = { CT: 500, MRI: 250 };
const SCAN_STORAGE = 120;
const SCAN_DIAGNOSIS = 450;

type ImagingOrder = Order & { kind: "照射"; values: Record<string, string> };
const isImaging = (order: Order): order is ImagingOrder => order.kind === "照射";
export const isScan = (method: ImagingMethod | undefined): method is "CT" | "MRI" =>
  method === "CT" || method === "MRI";

/** 1 枚目は全部、2～5 枚目は半分、6 枚目からは数えない */
const sheetWeight = (count: number) => 1 + 0.5 * (Math.min(count, 5) - 1);

const labelOf = ({ values: v }: ImagingOrder) => [v.equipment, v.side, v.part].filter(Boolean).join(" ");

/**
 * 照射の費用。others には、同じ患者のほかのオーダーを渡す。
 * コンピューター断層診断と 2 回目からの割合は、外来と入院を合わせて月ごとに数える（BR-267）。
 */
function imagingCosts(orders: Order[], others: Order[], masters: CostMasters): OrderCosts {
  const costs: OrderCosts = { units: [], problems: [] };
  const deviceOf = (order: ImagingOrder) => masters.imagingDevices.find((d) => d.name === order.values.equipment);
  const performed = orders.filter(isImaging).filter((order) => {
    if (!order.isPerformed)
      costs.problems.push({
        orderId: order.id,
        severity: "黄",
        message: `照射「${labelOf(order)}」は、まだ実施されていないので、算定していません。`,
      });
    return order.isPerformed && order.startDate;
  });

  // エックス線は、同じ日、同じ部位、同じ方法の枚数をまとめる（BR-266）
  type Group = { on: string; part: string; method: XrayMethod; sheets: number; base: number; shot: number };
  const groups = new Map<string, Group>();
  for (const order of performed) {
    const { values: v } = order;
    const device = deviceOf(order);
    const on = order.startDate!;
    if (!device) continue;
    if (v.contrastMedicine) {
      const medicine = masters.contrastMedicines.find((m) => m.name === v.contrastMedicine);
      costs.units.push({
        on,
        code: "70",
        name: v.contrastMedicine,
        note: `${v.contrastQuantity}mL`,
        points: medicinePoints((medicine?.price ?? 0) * Number(v.contrastQuantity)),
      });
    }
    if (device.method === "透視") {
      costs.units.push({ on, code: "70", name: "透視診断", note: v.part, points: 110 });
      costs.problems.push({
        orderId: order.id,
        severity: "黄",
        message: "透視を、撮影や処置の補助として行ったときは算定できません。確かめてください。",
      });
    } else if (isScan(device.method)) {
      costs.units.push(...scanUnits(order, device.method, device.performance ?? "その他"));
    } else {
      const option = masters.imagingOptions.find((o) => o.kind === "部位" && o.name === v.part);
      const { diagnosis, shot } = XRAY[device.method];
      const place = `${option?.partGroup ?? v.part}/${v.side === "両側" ? "" : (v.side ?? "")}`;
      const key = `${on}/${place}/${device.method}`;
      const group = groups.get(key);
      const base = diagnosis ?? PLAIN_DIAGNOSIS[option?.diagnosisClass ?? "その他"];
      groups.set(key, {
        on,
        method: device.method,
        part: [v.side, v.part].filter(Boolean).join(" "),
        sheets: (group?.sheets ?? 0) + Number(v.imageCount || 1),
        base: Math.max(base, group?.base ?? 0),
        shot: shot[device.isDigital ? 1 : 0],
      });
      const injection = CONTRAST_INJECTION[v.contrastMethod];
      if (injection)
        costs.units.push({ on, code: "70", name: `造影剤の注入（${v.contrastMethod}）`, points: injection });
      else if (v.contrastMethod && injection === undefined)
        costs.problems.push({
          orderId: order.id,
          severity: "黄",
          message: `造影剤の注入（${v.contrastMethod}）の費用は、手で足してください。`,
        });
    }
  }

  // 同じ部位で方法が 2 種類以上なら、2 種類目からの診断を半分にし、電子画像管理は主な撮影だけに付ける
  const all = [...groups.entries()].map(([key, group]) => ({ ...group, place: key.slice(0, key.lastIndexOf("/")) }));
  for (const group of all) {
    const same = all.filter((g) => g.place === group.place);
    const isFirst = same[0] === group;
    const isMain = same.toSorted((a, b) => b.shot - a.shot)[0] === group;
    const weight = XRAY[group.method].isSeries ? 1 : sheetWeight(group.sheets);
    const diagnosis = Math.round(group.base * weight * (isFirst ? 1 : 0.5));
    const shot = Math.round(group.shot * weight);
    const storage = isMain ? XRAY[group.method].storage : 0;
    costs.units.push({
      on: group.on,
      code: "70",
      name: `${group.method}　${group.part}　${group.sheets}枚`,
      note: `診断 ${diagnosis}＋撮影 ${shot}${storage ? `＋電子画像管理 ${storage}` : ""}`,
      points: diagnosis + shot + storage,
    });
  }
  return costs;

  function scanUnits(order: ImagingOrder, method: "CT" | "MRI", performance: string) {
    const { facilityNotation } = deviceOf(order)!;
    const on = order.startDate!;
    const isAccepted =
      performance === "その他" ||
      masters.facilityStandards.some((s) => s.shortName === facilityNotation && s.status === "受理");
    if (!isAccepted) {
      costs.problems.push({
        orderId: order.id,
        severity: "黄",
        message: `${method}（${performance}）の届出がないので、算定していません。`,
      });
      return [];
    }
    // 同じ月に先に撮ったものがあるか
    const isAgain = [...others, ...orders].some(
      (o) =>
        o.id !== order.id &&
        isImaging(o) &&
        o.isPerformed &&
        isScan(deviceOf(o)?.method) &&
        o.startDate?.slice(0, 7) === on.slice(0, 7) &&
        (o.startDate < on || (o.startDate === on && Number(o.id) < Number(order.id))),
    );
    const points = SCAN_POINTS[method][performance] * (isAgain ? 0.8 : 1);
    const contrast = order.values.contrastMedicine ? SCAN_CONTRAST[method] : 0;
    return [
      {
        on,
        code: "70",
        name: `${method}　${order.values.part}`,
        note: [
          `撮影 ${points}${isAgain ? "（同じ月の 2 回目から 80%）" : ""}`,
          contrast && `造影剤使用加算 ${contrast}`,
          `電子画像管理 ${SCAN_STORAGE}`,
        ]
          .filter(Boolean)
          .join("＋"),
        points: points + contrast + SCAN_STORAGE,
      },
      ...(isAgain ? [] : [{ on, code: "70", name: "コンピューター断層診断", note: "月 1 回", points: SCAN_DIAGNOSIS }]),
    ];
  }
}

const TRANSFUSION_FIRST = 450;
const TRANSFUSION_NEXT = 350;
const TRANSFUSION_UNIT_ML = 200;
/** 前の輸血からこの日数までは、同じ一連とする */
const SERIES_DAYS = 7;

function transfusionCosts(orders: Order[], others: Order[], masters: CostMasters): OrderCosts {
  const costs: OrderCosts = { units: [], problems: [] };
  for (const order of orders) {
    if (order.kind !== "輸血" || !order.startDate) continue;
    const on = order.startDate;
    const report = (severity: Problem["severity"], message: string) =>
      costs.problems.push({ orderId: order.id, severity, message });
    const product = masters.bloodProducts.find((p) => p.name === order.values.product);
    if (!product) continue;
    const bags = Number(order.values.units) / product.unitsPerBag;
    costs.units.push({
      on,
      code: "50",
      name: product.name,
      note: `${bags}袋`,
      points: medicinePoints(product.price * bags),
    });
    if (product.kind === "血漿") {
      report("黄", `「${product.name}」は注射として算定します。点滴の手技を手で足してください。`);
      continue;
    }
    // 注入した量と、原材料になった血液の量の、少ないほうを使う（BR-268）
    const amount = bags * Math.min(product.volume, product.sourceVolume);
    const isContinued = [...others, ...orders].some(
      (o) =>
        o.id !== order.id &&
        o.kind === "輸血" &&
        o.startDate &&
        o.startDate < on &&
        addDays(o.startDate, SERIES_DAYS) >= on,
    );
    const times = Math.ceil(amount / TRANSFUSION_UNIT_ML);
    const points = isContinued ? times * TRANSFUSION_NEXT : TRANSFUSION_FIRST + (times - 1) * TRANSFUSION_NEXT;
    costs.units.push({ on, code: "50", name: "保存血液輸血", note: `${amount}mL`, points });
    if (!masters.patientFiles.some((f) => f.patientId === order.patientId && f.folder === "同意書"))
      report("黄", "輸血の説明の文書がありません。文書で説明していないと、輸血は算定できません。");
    report("青", "血液型、不規則抗体、交叉試験の加算は、行った検査を確かめて足してください。");
  }
  return costs;
}

/** 照射と輸血の費用と、確かめること。others は、同じ患者のほかのオーダー */
export function orderCosts(orders: Order[], others: Order[], masters: CostMasters): OrderCosts {
  const valid = others.filter((o) => o.status !== "取消済");
  const imaging = imagingCosts(orders, valid, masters);
  const transfusion = transfusionCosts(orders, valid, masters);
  return {
    units: [...imaging.units, ...transfusion.units],
    problems: [...imaging.problems, ...transfusion.problems],
  };
}

import { formatShortDate, toHalfWidth } from "@/lib/format";
import { CANCELLED, type OrderKind, type OrderView, type RpView } from "./order-view";

/** 1000.500 → 1000.5 */
export const plain = (value: string) => String(Number(value));

type Part = string | number | null | undefined | false;
const present = (parts: Part[]) => parts.filter(Boolean).join("　");

/** カードと一覧に出す、オーダーの短い内容。処方と注射は Rp ごとに出すので、薬の名前だけを並べる */
export function summarizeOrder({ content }: Pick<OrderView, "content">): string {
  switch (content.__typename) {
    case "Prescription":
    case "Injection":
      return content.rps.flatMap((rp) => rp.items.map((item) => item.name)).join("、");
    case "LabTestContent":
      return content.tests.map(({ labTest }) => labTest.name).join("、");
    case "PhysiologicalContent":
      return content.procedures.map(({ procedure }) => toHalfWidth(procedure.name)).join("、");
    case "ImagingContent":
      return present([content.imaging.modality, `${content.imaging.laterality ?? ""}${content.imaging.bodyPart}`]);
    case "RehabilitationContent":
      return present([content.rehabilitation.diseaseCategory, content.disease.displayName]);
    case "MealContent":
      return [content.diet, content.staple, content.side, content.tube, content.drink]
        .flatMap((item) => item?.name ?? [])
        .join("、");
    case "AccountingRequestContent":
      return [
        ...content.requests.map(
          ({ name, item }) =>
            `${toHalfWidth(name)}${item.minutes ? ` ${item.minutes}分` : ""} × ${plain(item.quantity)}`,
        ),
        ...content.undecided.map(({ name, quantity }) => `${name}（会計で決める） × ${plain(quantity)}`),
      ].join("、");
    case "TransfusionContent":
      return present([content.transfusion.product, `${content.transfusion.units}単位`]);
  }
}

/** 急ぐオーダーか。いまは、検体検査だけが「至急」を持つ */
export const isUrgent = (content: OrderView["content"]) =>
  content.__typename === "LabTestContent" && content.tests.some(({ item }) => item.isUrgent);

/** 短い内容に入れなかった項目 */
export function orderDetails({
  content,
  order,
}: {
  content: OrderView["content"];
  order: { note: string | null };
}): string[] {
  const note = order.note && `備考：${order.note}`;
  return [...contentDetails(content), note].filter((detail): detail is string => !!detail);
}

function contentDetails(content: OrderView["content"]): Part[] {
  switch (content.__typename) {
    case "Prescription":
    case "Injection":
      return [];
    case "LabTestContent": {
      // すべて至急なら、見出しの印だけで分かる
      const urgent = content.tests.filter(({ item }) => item.isUrgent).map(({ labTest }) => labTest.name);
      return urgent.length < content.tests.length && urgent.length > 0 ? [`至急：${urgent.join("、")}`] : [];
    }
    case "PhysiologicalContent":
      return content.procedures.map(({ item, procedure }) => item.comment && `${procedure.name}：${item.comment}`);
    case "ImagingContent": {
      const { directions, imageCount, condition, contrastMethod, contrastQuantity, supplement } = content.imaging;
      const { contrastMedicine: medicine } = content;
      return [
        directions,
        imageCount && `${imageCount}枚`,
        condition,
        medicine && `造影 ${medicine.name} ${plain(contrastQuantity ?? "0")}${medicine.unit}`,
        contrastMethod,
        supplement,
      ];
    }
    case "RehabilitationContent": {
      const v = content.rehabilitation;
      return [
        `${v.startReason} ${formatShortDate(v.startDateForLimit)}`,
        v.hasPt && `理学療法${v.ptContent ? `：${v.ptContent}` : ""}`,
        v.hasOt && `作業療法${v.otContent ? `：${v.otContent}` : ""}`,
        v.hasSt && `言語聴覚療法${v.stContent ? `：${v.stContent}` : ""}`,
        v.complication && `合併症：${v.complication}`,
        v.contraindication && `禁忌・注意：${v.contraindication}`,
        v.goal && `ゴール：${v.goal}`,
        v.location,
        ...content.acutePeriods.map(
          (p) =>
            `急性期の状態 ${p.state}：${formatShortDate(p.startedOn)}～${p.endedOn ? formatShortDate(p.endedOn) : ""}`,
        ),
        additionLimits(content.additionPeriods),
      ];
    }
    case "MealContent": {
      const { startTiming, endTiming, specialDietKind, specialDietDisease, caution } = content.meal;
      return [
        `${startTiming}から`,
        endTiming && `${endTiming}まで`,
        specialDietKind && `特別食加算 ${specialDietKind}（${specialDietDisease}）`,
        caution,
      ];
    }
    case "AccountingRequestContent":
      // 項目が一つだけなら、名前は上に出ているので、補足だけを書く
      return accountingNotes(content).map(([name, note]) =>
        content.requests.length + content.undecided.length > 1 ? `${name}：${note}` : note,
      );
    case "TransfusionContent": {
      const { scheduledTime, emergencyReason } = content.transfusion;
      return [scheduledTime, content.bags && `${content.bags}袋`, emergencyReason && `緊急：${emergencyReason}`];
    }
  }
}

/** 加算ごとの、最後の日。同じ加算は期間が分かれて届く（BR-104） */
function additionLimits(periods: { addition: string; to: string }[]) {
  const limits = new Map<string, string>();
  for (const { addition, to } of periods) limits.set(addition, max(limits.get(addition), to));
  return (
    limits.size > 0 && `加算の期限：${[...limits].map(([name, to]) => `${name} ${formatShortDate(to)}`).join("、")}`
  );
}

const max = (a: string | undefined, b: string) => (a && a > b ? a : b);

/** Rp の 1 行。用法、日数、手技など */
export function describeRp({ rp, usageName, timings }: RpView): string {
  return present([
    rp.injectionTechnique,
    usageName,
    rp.usageNote,
    rp.infusionRate,
    timings.map(({ scheduledTime, timing }) => scheduledTime ?? timing).join("・"),
    rp.repeatCount && `${rp.repeatCount}回分`,
    rp.days && `${rp.days}日分`,
    rp.intervalDays ? `${rp.intervalDays}日おき` : null,
    rp.bodySite,
    rp.dispensingInstruction,
    rp.discontinuedFrom && `${formatShortDate(rp.discontinuedFrom)} から中止`,
  ]);
}

/** 薬の名前と用量を並べる。例：架空の降圧錠 1日1錠 */
export const describeMedicines = ({ rp, items }: RpView) =>
  items.map(({ name, item }) => `${name} ${doseLabel(rp)}${plain(item.dose)}${item.unit}`).join("、");

/** 用量が何の量かを示す。内用は 1 日量、頓用は 1 回量、外用は全部の量とする */
export function doseLabel({ dosageForm, isAsNeeded }: { dosageForm: string; isAsNeeded?: boolean | null }) {
  if (dosageForm === "外用") return "全量";
  if (dosageForm === "注射") return "1回";
  return isAsNeeded ? "1回" : "1日";
}

const ONE_DAY_KINDS: OrderKind[] = ["検体検査", "生体検査", "照射", "会計依頼", "輸血"];

export function orderPeriod({ order }: { order: Pick<OrderView["order"], "kind" | "startDate" | "endDate"> }): string {
  if (!order.startDate) return "日付未定";
  if (ONE_DAY_KINDS.includes(order.kind) || order.startDate === order.endDate) return formatShortDate(order.startDate);
  return `${formatShortDate(order.startDate)}～${order.endDate ? formatShortDate(order.endDate) : ""}`;
}

export const isCancelled = ({ order }: OrderView) => CANCELLED.includes(order.status);

const accountingNotes = (content: Extract<OrderView["content"], { __typename?: "AccountingRequestContent" }>) =>
  [
    ...content.requests.map(({ name, item }) => [name, item.note ?? ""]),
    ...content.undecided.map(({ name, choiceValues, note }) => [
      name,
      present([choiceValues?.replaceAll("\n", "、"), note]),
    ]),
  ].filter(([, note]) => note);

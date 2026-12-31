import { Badge } from "@/components/ui/badge";
import type { Order, OrderStatus, OtcJudgement, Prescription } from "@/fake/types";
import { formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import { orderDetails, orderPeriod, summarizeOrder } from "./order-forms";
import { OtcJudgementField } from "./otc-judgement-field";
import { usePregnancyAnswers } from "./pregnancy-check";
import { amountOf, doseLabel, needsOtcJudgement } from "./prescription";

type OnJudge = (rpIndex: number, itemIndex: number, judgement: OtcJudgement) => void;

/** 1 件のオーダー。過去の記録と今日の記録で同じ見た目にする。 */
export function OrderCard({
  order,
  on,
  actions,
  onJudge,
  showsPeriod,
}: {
  order: Order;
  on: string;
  actions?: React.ReactNode;
  /** 渡すと、特別の料金をここで選べる */
  onJudge?: OnJudge;
  showsPeriod?: boolean;
}) {
  const isCancelled = order.status === "取消済" || order.status === "取消確認済";

  return (
    <section
      aria-label={order.kind}
      className={cn("flex flex-col gap-2 rounded-lg bg-muted px-3.5 py-3", isCancelled && "opacity-65")}
    >
      <div className="flex min-h-6 items-center gap-2.5">
        <h4 className="font-bold">{order.kind}</h4>
        {order.kind === "処方" && (
          <span className="text-xs text-muted-foreground">
            {[order.category, order.dispensing, order.refillCount && `リフィル${order.refillCount}回`]
              .filter(Boolean)
              .join("　")}
          </span>
        )}
        {showsPeriod && <span className="text-xs text-muted-foreground">{orderPeriod(order)}</span>}
        {order.kind === "検体検査" && order.isUrgent && <Badge variant="problem">至急</Badge>}
        {order.stoppedFrom ? (
          <Badge variant="secondary">中止</Badge>
        ) : (
          order.isPerformed && <Badge variant="done">実施済</Badge>
        )}
        <OrderStatusBadge status={order.status} />
        <div className="ml-auto flex gap-1">{actions}</div>
      </div>
      {order.kind === "処方" ? (
        <PrescriptionLines order={order} on={on} onJudge={onJudge} />
      ) : (
        <p>
          {summarizeOrder(order)}
          <span className="ml-3 text-muted-foreground">{orderDetails(order).join("　")}</span>
        </p>
      )}
    </section>
  );
}

/** 「有効」は普通の状態なので出さない */
export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  if (status === "有効") return null;
  return <Badge className="bg-background font-normal text-muted-foreground">{status}</Badge>;
}

function PrescriptionLines({ order, on, onJudge }: { order: Order & Prescription; on: string; onJudge?: OnJudge }) {
  const { today: answer } = usePregnancyAnswers(order.patientId);
  return order.rps.map((rp, rpIndex) => (
    <div key={rpIndex} className="flex flex-col gap-1.5 rounded-md bg-background px-3.5 py-2">
      {rp.items.map((item, itemIndex) => (
        <div key={item.medicine.id} className="flex flex-col gap-1.5">
          <p className="flex flex-wrap gap-x-3">
            <span className="font-medium">{item.medicine.name}</span>
            <span>
              {doseLabel(rp)} {item.dose}
              {item.medicine.unit}
            </span>
            {item.genericSubstitution && (
              <span className="text-muted-foreground">
                後発品：{item.genericSubstitution}
                {item.substitutionReason && `（${item.substitutionReason}）`}
              </span>
            )}
            {item.source && <span className="text-muted-foreground">{item.source}</span>}
            {item.comment && (
              <span className="text-muted-foreground">
                {item.comment}
                {item.printsComment && "（備考欄に印字）"}
              </span>
            )}
          </p>
          {!onJudge && item.otcJudgement && (
            <p className="text-muted-foreground">
              特別の料金：
              {item.otcJudgement.result === "○" ? "○ 支払う" : `― 支払わない（${item.otcJudgement.exemptReason}）`}
            </p>
          )}
          {onJudge && needsOtcJudgement(item.medicine, on) && (
            <OtcJudgementField
              id={`order-${order.id}-${rpIndex}-${itemIndex}`}
              medicine={item.medicine}
              answer={answer}
              value={item.otcJudgement}
              onChange={(judgement) => onJudge(rpIndex, itemIndex, judgement)}
            />
          )}
        </div>
      ))}
      <p className="flex gap-3 text-muted-foreground">
        <span>{[rp.usage?.name, rp.usageNote].filter(Boolean).join("　")}</span>
        <span className="ml-auto text-foreground">
          {rp.stoppedFrom && <strong className="mr-3">{formatShortDate(rp.stoppedFrom)} から中止</strong>}
          {amountOf(rp)}
        </span>
      </p>
    </div>
  ));
}

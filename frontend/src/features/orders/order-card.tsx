"use client";

import { Fragment, useState } from "react";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { OtcJudgementInput } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { ORDER_ICONS } from "./order-icons";
import { describeRp, doseLabel, isCancelled, orderDetails, orderPeriod, plain, summarizeOrder } from "./order-summary";
import type { OrderView, RpView } from "./order-view";
import { OtcJudgementField } from "./otc-judgement-field";
import { describeJudgement, isJudged, type OtcCheck, type OtcMedicine } from "./otc-similar";

const JUDGE = graphql(`
  mutation JudgeOtcSimilar($orderRpItemId: Long!, $input: OtcJudgementInput!) {
    judgeOtcSimilar(orderRpItemId: $orderRpItemId, input: $input) {
      doctorName
    }
  }
`);

/** 1 件のオーダー。過去の記録と今日の記録で同じ見た目にする。 */
export function OrderCard({
  view,
  actions,
  check,
  showsPeriod,
  isGrouped,
}: {
  view: OrderView;
  actions?: React.ReactNode;
  /** 渡すと、特別の料金をここで選べる */
  check?: OtcCheck;
  showsPeriod?: boolean;
  /** 種類ごとにまとめた中に出すとき。絵と種類は、まとめた側に書く */
  isGrouped?: boolean;
}) {
  const { order, content } = view;
  const Icon = ORDER_ICONS[order.kind];
  const rps = content.__typename === "Prescription" || content.__typename === "Injection" ? content.rps : undefined;
  const isUrgent = content.__typename === "LabTestContent" && content.tests.some(({ item }) => item.isUrgent);

  return (
    <section
      aria-label={order.kind}
      className={cn("flex flex-col gap-1.5 px-3 py-2.5", isCancelled(view) && "opacity-65")}
    >
      <div className="flex min-h-6 flex-wrap items-center gap-x-2 gap-y-1">
        {!isGrouped && (
          <>
            <span className="flex size-6 flex-none items-center justify-center rounded-sm bg-accent text-primary">
              <Icon className="size-4" aria-hidden />
            </span>
            <h4 className="font-bold">{order.kind}</h4>
          </>
        )}
        {order.kind === "処方" && rps && (
          <span className="text-xs text-muted-foreground">
            {[
              rps[0]?.rp.prescriptionType !== "外来" && rps[0]?.rp.prescriptionType,
              rps[0]?.rp.dispensing,
              order.refillCount && `リフィル${order.refillCount}回`,
            ]
              .filter(Boolean)
              .join("　")}
          </span>
        )}
        {showsPeriod && order.startDate && <span className="text-xs text-muted-foreground">{orderPeriod(view)}</span>}
        {!order.startDate && <Badge variant="pending">日付未定</Badge>}
        {isUrgent && <Badge variant="problem">至急</Badge>}
        {/* 「有効」は普通の状態なので出さない */}
        {order.status !== "有効" && (
          <Badge variant="outline" className="font-normal text-muted-foreground">
            {order.status}
          </Badge>
        )}
        <div className="ml-auto flex gap-1">{actions}</div>
      </div>
      {rps ? (
        <>
          {rps.map((rp) => (
            <RpLines key={rp.rp.id} view={rp} check={check} isGrouped={isGrouped} />
          ))}
          {order.note && <p className={cn("text-muted-foreground", !isGrouped && "pl-8")}>備考：{order.note}</p>}
        </>
      ) : (
        <p className={cn(!isGrouped && "pl-8")}>
          <Summary text={summarizeOrder(view)} />
          <span className="ml-3 text-muted-foreground">{orderDetails(view).join("　")}</span>
        </p>
      )}
    </section>
  );
}

/** 初めに見せる項目の数。これより多いと、残りは数だけにする */
const SHOWN_ITEMS = 5;

/** 検査の項目など、「、」で並ぶもの。多いときは、押すと残りを出す */
function Summary({ text }: { text: string }) {
  const [showsAll, setShowsAll] = useState(false);
  const items = text.split("、");
  if (showsAll || items.length <= SHOWN_ITEMS + 1) return text;
  return (
    <>
      {items.slice(0, SHOWN_ITEMS).join("、")}
      <Button
        variant="ghost"
        size="xs"
        className="ml-1 align-baseline text-info hover:text-info"
        onClick={() => setShowsAll(true)}
      >
        ほか {items.length - SHOWN_ITEMS} 項目
      </Button>
    </>
  );
}

function RpLines({ view, check, isGrouped }: { view: RpView; check?: OtcCheck; isGrouped?: boolean }) {
  return (
    <div
      className={cn(
        "flex flex-col gap-1 border-dashed border-rule not-last:border-b not-last:pb-1.5",
        !isGrouped && "ml-8",
      )}
    >
      {view.items.map(({ item, name, otcSimilarJudgement: judgement }) => {
        const medicine = check?.medicines.find((m) => m.facilityMedicineId === item.facilityMedicineId);
        const notes = [
          item.genericSubstitution &&
            `後発品：${item.genericSubstitution}${item.noSubstitutionReason ? `（${item.noSubstitutionReason}）` : ""}`,
          item.isBroughtIn && "持参薬",
          item.isWardStock && "病棟の配置薬",
          item.comment && `${item.comment}${item.isCommentPrinted ? "（備考欄に印字）" : ""}`,
        ].filter(Boolean);
        return (
          <div key={item.id} className="flex flex-col gap-1.5">
            <p className="flex flex-wrap gap-x-3">
              <span className="font-medium">{name}</span>
              <span>
                {doseLabel(view.rp)} {plain(item.dose)}
                {item.unit}
              </span>
              {notes.length > 0 && <span className="text-muted-foreground">{notes.join("　")}</span>}
            </p>
            {check && medicine && !check.automaticReason ? (
              <Judgement itemId={item.id} name={name} medicine={medicine} check={check} saved={judgement} />
            ) : (
              judgement && <p className="text-muted-foreground">特別の料金：{describeJudgement(judgement)}</p>
            )}
          </div>
        );
      })}
      <p className="text-muted-foreground">
        {/* 「28日分」などの途中で折り返さない */}
        {describeRp(view)
          .split("　")
          .map((part, index) => (
            <Fragment key={index}>
              {index > 0 && " "}
              <span className="mr-2.5 inline-block">{part}</span>
            </Fragment>
          ))}
      </p>
    </div>
  );
}

/** 保存した処方の、特別の料金を選ぶ */
function Judgement({
  itemId,
  name,
  medicine,
  check,
  saved,
}: {
  itemId: number;
  name: string;
  medicine: OtcMedicine;
  check: OtcCheck;
  saved: OtcJudgementInput | null;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  // 選び始めるまでは、保存した内容を見せる
  const [draft, setDraft] = useState<OtcJudgementInput | null>(null);
  const suggested = medicine.suggestedResult && { result: medicine.suggestedResult };

  if (saved && !draft) {
    return (
      <p className="flex items-center gap-2 text-muted-foreground">
        特別の料金：{describeJudgement(saved)}
        <Button variant="ghost" size="xs" onClick={() => setDraft(saved)}>
          選び直す
        </Button>
      </p>
    );
  }
  return (
    <>
      <OtcJudgementField
        id={`judgement-${itemId}`}
        name={name}
        medicine={medicine}
        answer={check.pregnancyAnswer}
        value={draft ?? suggested}
        onChange={setDraft}
      />
      <Refusal reasons={reasons} />
      {isJudged(draft ?? suggested) && (
        <Button
          size="sm"
          className="self-end"
          disabled={isSending}
          onClick={() =>
            submit(async () => {
              await act(JUDGE, { orderRpItemId: itemId, input: (draft ?? suggested)! });
              setDraft(null);
            })
          }
        >
          これで決める
        </Button>
      )}
    </>
  );
}

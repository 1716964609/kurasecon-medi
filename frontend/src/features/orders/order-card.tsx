"use client";

import { useState } from "react";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { OtcJudgementInput } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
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
}: {
  view: OrderView;
  actions?: React.ReactNode;
  /** 渡すと、特別の料金をここで選べる */
  check?: OtcCheck;
  showsPeriod?: boolean;
}) {
  const { order, content } = view;
  const rps = content.__typename === "Prescription" || content.__typename === "Injection" ? content.rps : undefined;
  const isUrgent = content.__typename === "LabTestContent" && content.tests.some(({ item }) => item.isUrgent);

  return (
    <section
      aria-label={order.kind}
      className={cn("flex flex-col gap-2 rounded-lg bg-muted px-3.5 py-3", isCancelled(view) && "opacity-65")}
    >
      <div className="flex min-h-6 flex-wrap items-center gap-2.5">
        <h4 className="font-bold">{order.kind}</h4>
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
          <Badge className="bg-background font-normal text-muted-foreground">{order.status}</Badge>
        )}
        <div className="ml-auto flex gap-1">{actions}</div>
      </div>
      {rps ? (
        <>
          {rps.map((rp) => (
            <RpLines key={rp.rp.id} view={rp} check={check} />
          ))}
          {order.note && <p className="text-muted-foreground">備考：{order.note}</p>}
        </>
      ) : (
        <p>
          {summarizeOrder(view)}
          <span className="ml-3 text-muted-foreground">{orderDetails(view).join("　")}</span>
        </p>
      )}
    </section>
  );
}

function RpLines({ view, check }: { view: RpView; check?: OtcCheck }) {
  return (
    <div className="flex flex-col gap-1.5 rounded-md bg-background px-3.5 py-2">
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
      <p className="text-muted-foreground">{describeRp(view)}</p>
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

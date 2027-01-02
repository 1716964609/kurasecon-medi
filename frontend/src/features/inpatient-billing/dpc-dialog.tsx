"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { graphql } from "@/gql";
import type { DpcCodingQuery } from "@/gql/graphql";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";

graphql(`
  fragment DpcClass on DpcClassification {
    code
    diseaseName
    day1
    day2
    day3
    points1
    points2
    points3
    isFeeForService
  }
`);

const DPC_CODING = graphql(`
  query DpcCoding($hospitalizationId: Long!) {
    dpcCoding(hospitalizationId: $hospitalizationId) {
      periodStart
      isSameSeries
      obstacles
      doubts
      feeForServiceReason
      feeForServiceTreatments
      bundledTreatments
      coding {
        status
        decidedAt
      }
      classification {
        ...DpcClass
      }
      candidates {
        judgements
        classification {
          ...DpcClass
        }
      }
      stage {
        period
        dayNumber
        points
      }
      diseases {
        disease {
          id
          displayName
          dpcRole
        }
        master {
          icd10Code
        }
      }
      monthlyAmounts {
        id
        yearMonth
        days1
        days2
        days3
        points
        adjustmentPoints
      }
    }
  }
`);

const DECIDE = graphql(`
  mutation DecideDpcCoding($hospitalizationId: Long!, $code: String) {
    decideDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {
      periodStart
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmDpcCoding($hospitalizationId: Long!, $code: String) {
    confirmDpcCoding(hospitalizationId: $hospitalizationId, classificationCode: $code) {
      periodStart
    }
  }
`);

const SWITCH = graphql(`
  mutation SwitchDpcToFeeForService($hospitalizationId: Long!, $reason: String!) {
    switchDpcToFeeForService(hospitalizationId: $hospitalizationId, reason: $reason) {
      periodStart
    }
  }
`);

/** 包括の対象外にする理由のコード（A4） */
const REASONS = [
  { value: "01", label: "入院後 24 時間以内の死亡" },
  { value: "02", label: "生後 1 週間以内の死亡" },
  { value: "03", label: "評価療養か患者申出療養（治験など）" },
  { value: "04", label: "臓器移植" },
  { value: "05", label: "包括の対象にならない入院料" },
  { value: "06", label: "別に定める手術など" },
  { value: "07", label: "短期滞在手術等基本料 3" },
  { value: "08", label: "別に定める高額な薬" },
  { value: "09", label: "医科点数表算定コード" },
  // 10（入院期間Ⅲを超えた）は、自動で付く
  { value: "11", label: "地域包括ケア病棟入院料の病棟に移った" },
];

type Coding = DpcCodingQuery["dpcCoding"];

/** D14 DPC 分類（UC-063） */
export function DpcDialog({ hospitalizationId, onClose }: { hospitalizationId: number; onClose: () => void }) {
  const query = useData(DPC_CODING, { hospitalizationId });
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>DPC 分類</DialogTitle>
          <DialogDescription>点数から逆に選ばず、病名、手術、処置、副傷病の順に決めます。</DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ dpcCoding }) => <CodingBody hospitalizationId={hospitalizationId} view={dpcCoding} onClose={onClose} />}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}

function CodingBody({
  hospitalizationId,
  view,
  onClose,
}: {
  hospitalizationId: number;
  view: Coding;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  // 決めるのは主治医だけ。医事課は見るだけにする（BR-173）
  const isDoctor = useMe()?.staff.role === "医師";
  const [isSwitching, setIsSwitching] = useState(false);
  const [chosen, setChosen] = useState<string | undefined>(
    view.classification?.code ?? (view.candidates.length === 1 ? view.candidates[0].classification.code : undefined),
  );
  const shown =
    view.candidates.find(({ classification }) => classification.code === chosen)?.classification ?? view.classification;
  const canDecide = isDoctor && view.obstacles.length === 0 && chosen !== undefined && !isSending;

  return (
    <>
      <div className="flex min-h-0 flex-col gap-3 overflow-y-auto">
        <ul aria-label="病名の役割" className="divide-y rounded-lg bg-muted px-4 py-1">
          {view.diseases.map(({ disease, master }) => (
            <li key={disease.id} className="flex justify-between gap-3 py-2">
              <span className="font-bold">{disease.displayName}</span>
              <span className="text-right text-muted-foreground">
                {disease.dpcRole}　{master.icd10Code}
              </span>
            </li>
          ))}
          {view.diseases.length === 0 && (
            <li className="py-2 text-muted-foreground">役割を示した病名がありません。「疾患」で登録してください。</li>
          )}
        </ul>
        {view.obstacles.map((obstacle) => (
          <Notice key={obstacle} tone="problem">
            {obstacle}
          </Notice>
        ))}
        {view.doubts.map((doubt) => (
          <Notice key={doubt} tone="pending" title="医師に確かめてください">
            {doubt}
          </Notice>
        ))}
        {view.isSameSeries && (
          <Notice tone="info">
            7 日以内の再入院なので、前の入院と合わせて {formatShortDate(view.periodStart)} から数えます。
          </Notice>
        )}
        {view.feeForServiceReason && (
          <Notice tone="info" title="出来高で計算します">
            {view.feeForServiceReason}
          </Notice>
        )}
        {view.candidates.length > 1 && (
          <div role="radiogroup" aria-label="分類の候補" className="flex flex-col gap-1.5">
            {view.candidates.map(({ classification, judgements }) => (
              <label key={classification.code} className="flex items-start gap-2.5 rounded-lg bg-muted px-4 py-2.5">
                <input
                  type="radio"
                  name="classification"
                  className="mt-1 accent-primary"
                  disabled={!isDoctor}
                  checked={chosen === classification.code}
                  onChange={() => setChosen(classification.code)}
                />
                <span>
                  <span className="font-bold">{classification.diseaseName}</span>
                  <span className="ml-2 text-muted-foreground">{classification.code}</span>
                  {classification.isFeeForService && (
                    <Badge variant="secondary" className="ml-2">
                      出来高
                    </Badge>
                  )}
                  {judgements.map((judgement) => (
                    <span key={judgement} className="block text-xs text-pending">
                      医師が判断：{judgement}
                    </span>
                  ))}
                </span>
              </label>
            ))}
          </div>
        )}
        {shown && (
          <>
            <p className="flex items-baseline gap-3">
              <strong className="text-lg">{shown.diseaseName}</strong>
              <span className="text-muted-foreground">{shown.code}</span>
              {view.coding && (
                <Badge variant={view.coding.status === "確定" ? "done" : "pending"} className="ml-auto">
                  {view.coding.status}
                </Badge>
              )}
            </p>
            {shown.isFeeForService ? (
              <p className="rounded-lg bg-muted px-4 py-3">
                入院日と点数の決まっていない分類です。決めると、医科点数表で計算します。
              </p>
            ) : (
              <ol className="grid grid-cols-3 gap-2">
                {(
                  [
                    ["Ⅰ", 1, shown.day1, shown.points1],
                    ["Ⅱ", shown.day1 + 1, shown.day2, shown.points2],
                    ["Ⅲ", shown.day2 + 1, shown.day3, shown.points3],
                  ] as const
                ).map(([name, from, to, points]) => {
                  const isCurrent = view.stage?.period === name;
                  return (
                    <li key={name} className={cn("rounded-lg bg-muted px-4 py-3", isCurrent && "bg-accent font-bold")}>
                      <p>
                        期間{name}　{from}～{to}日
                      </p>
                      <p className="text-lg">{formatNumber(points)}点／日</p>
                      {isCurrent && <p className="text-xs">今は {view.stage?.dayNumber} 日目</p>}
                    </li>
                  );
                })}
              </ol>
            )}
          </>
        )}
        {view.stage?.period === "出来高" && (
          <Notice tone="info">期間Ⅲを過ぎたので、出来高で計算します（{view.stage.dayNumber} 日目）。</Notice>
        )}
        {view.monthlyAmounts.length > 0 && (
          <ul aria-label="月ごとの点数" className="divide-y rounded-lg bg-muted px-4 py-1">
            {view.monthlyAmounts.map((amount) => (
              <li key={amount.id} className="flex items-baseline gap-3 py-2">
                {formatMonth(amount.yearMonth)}
                <span className="text-xs text-muted-foreground">
                  Ⅰ {amount.days1}日　Ⅱ {amount.days2}日　Ⅲ {amount.days3}日
                </span>
                <span className="ml-auto font-medium">{formatNumber(amount.points)}点</span>
                {!!amount.adjustmentPoints && (
                  <span className="text-xs">調整 {formatNumber(amount.adjustmentPoints)}点</span>
                )}
              </li>
            ))}
            <li className="py-2 text-xs text-muted-foreground">自院の係数を掛けた点数です。</li>
          </ul>
        )}
        <Treatments label="包括に含まれる治療" names={view.bundledTreatments} />
        <Treatments label="出来高で請求する治療" names={view.feeForServiceTreatments} />
        {!isDoctor && <Notice tone="info">分類を決めるのは主治医です。疑問があれば、医師に確かめてください。</Notice>}
        <Refusal reasons={reasons} />
      </div>
      <DialogFooter>
        {isDoctor && (
          <Button variant="ghost" className="mr-auto" onClick={() => setIsSwitching(true)}>
            出来高に切り替える
          </Button>
        )}
        <Button variant="secondary" onClick={onClose}>
          閉じる
        </Button>
        {isDoctor && (
          <>
            <Button
              variant="secondary"
              disabled={!canDecide}
              onClick={() => submit(() => act(DECIDE, { hospitalizationId, code: chosen }))}
            >
              この分類にする
            </Button>
            <Button
              disabled={!canDecide}
              title="退院するときに、もう一度確かめて確定します"
              onClick={() => submit(() => act(CONFIRM, { hospitalizationId, code: chosen }))}
            >
              退院時の確定
            </Button>
          </>
        )}
      </DialogFooter>
      {isSwitching && (
        <FormDialog
          open
          onOpenChange={setIsSwitching}
          title="出来高に切り替える"
          description="包括の対象外のときだけ使います。"
          fields={[{ name: "reason", label: "理由", type: "select", options: REASONS, required: true }]}
          action="切り替える"
          onSave={async ({ reason }) => {
            await act(SWITCH, { hospitalizationId, reason });
            setIsSwitching(false);
          }}
        />
      )}
    </>
  );
}

function Treatments({ label, names }: { label: string; names: string[] }) {
  if (names.length === 0) return null;
  return (
    <p className="text-[0.8125rem]">
      <span className="mr-2 text-muted-foreground">{label}</span>
      {names.join("、")}
    </p>
  );
}

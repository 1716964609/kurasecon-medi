import Link from "next/link";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { accidentsOn, combinationNameOf } from "@/fake/screens/accidents/combination";
import { formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import type { InsuranceShare } from "./insurance-burden";

const LABELS = { technical: "技術", medicine: "薬剤等", examination: "診察", other: "その他と食事" } as const;

/** 事故の分を、だれがいくら払うか（BR-325）。自賠責の基準なら、明細書の欄ごとの額も出す */
export function AccidentPayer({ share }: { share: InsuranceShare }) {
  const { accident } = share;
  if (!accident) return null;
  const { method, payer, totals } = accident;
  return (
    <div className="flex flex-col gap-1 text-[0.8125rem]">
      {totals && (
        <dl className="flex flex-col gap-0.5">
          {(Object.keys(LABELS) as (keyof typeof LABELS)[])
            .filter((key) => totals[key] > 0)
            .map((key) => (
              <div key={key} className="flex justify-between">
                <dt className="text-muted-foreground">{LABELS[key]}</dt>
                <dd>{formatYen(Math.round(totals[key] / 1000))}</dd>
              </div>
            ))}
          <div className="flex justify-between font-bold">
            <dt>事故の診療費</dt>
            <dd>{formatYen(totals.total)}</dd>
          </div>
        </dl>
      )}
      <p className={method === "確認中" ? "font-bold text-pending" : "text-muted-foreground"}>
        {method === "確認中"
          ? "だれが払うかは、まだ決まっていません。"
          : payer
            ? `${payer}が払います。患者の負担は 0 円です。`
            : method === "窓口で全額"
              ? "患者が全額を払い、自分で自賠責に請求します。"
              : "第三者行為として、健康保険で計算します。"}
      </p>
    </div>
  );
}

/**
 * 事故のある患者の会計で、確かめること。
 * 支払方法が決まるまでは確定できない（BR-320）。事故の分かどうかを選んでいない項目も知らせる（UC-082 の手順 2）
 */
export function useAccidentChecks(patient: Patient, on: string, insurances: (string | undefined)[]) {
  const { data } = useFakeStore();
  const active = accidentsOn(data, patient.id, on).filter(({ route }) => route.method !== "労災");
  const names = active.map(({ accident, route }) => combinationNameOf(patient, accident, route));
  const undecided = active.filter(
    ({ accident, route }) =>
      route.method === "確認中" && insurances.includes(combinationNameOf(patient, accident, route)),
  );
  /** 治療が終わった後に、事故の組合せが残っている（UC-089 の A5） */
  const expired = insurances.some(
    (name) => name && (name.startsWith("自賠責") || name.includes("第三者行為")) && !names.includes(name),
  );
  return {
    names,
    undecided: undecided.map(({ accident }) => accident),
    unassigned: names.length > 0 ? insurances.filter((name) => name === undefined).length : 0,
    expired,
  };
}

export function AccidentNotices({
  patient,
  checks,
  onAssign,
}: {
  patient: Patient;
  checks: ReturnType<typeof useAccidentChecks>;
  /** 選んでいない項目を、すべて事故の分にする。渡さないときは知らせるだけにする */
  onAssign?: (name: string) => void;
}) {
  return (
    <>
      {checks.undecided.map((accident) => (
        <Notice key={accident.id} tone="problem" title="確定できません">
          {formatShortDate(accident.accidentDate)} の事故の支払方法が「確認中」です。だれが払うかを決めてください。
          <Link
            href={`/patients/${patient.id}/accidents?accident=${accident.id}`}
            className="mt-1.5 block font-bold underline underline-offset-4"
          >
            患者の交通事故を開く
          </Link>
        </Notice>
      ))}
      {checks.expired && (
        <Notice tone="pending" title="支払方法が、この日には終わっています">
          事故の治療が終わったか、支払方法を切り替えています。項目の保険を選び直してください。
        </Notice>
      )}
      {checks.unassigned > 0 && (
        <Notice tone="info" title="確認してください">
          事故の分かどうかを選んでいない項目が {checks.unassigned} 件あります。選ばないと、ふだんの保険で計算します。
          {onAssign && (
            <span className="mt-2 flex flex-wrap gap-2">
              {checks.names.map((name) => (
                <Button key={name} variant="ghost" size="sm" className="bg-background" onClick={() => onAssign(name)}>
                  すべて「{name}」にする
                </Button>
              ))}
            </span>
          )}
        </Notice>
      )}
    </>
  );
}

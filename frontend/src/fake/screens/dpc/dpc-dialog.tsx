"use client";

import { CLOSE, FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { nextId, useFakeStore } from "@/fake/store";
import type { Hospitalization } from "@/fake/types";
import { formatNumber } from "@/lib/money";
import { cn } from "@/lib/utils";
import { checkCoding, classify, dayOfStay, periodOn } from "./dpc";

const FEE_FOR_SERVICE_REASONS = ["入院から 24 時間以内の死亡", "治験", "移植", "高額な薬"];

/** D14 DPC 分類（UC-063） */
export function DpcDialog({ stay, onClose }: { stay: Hospitalization | null; onClose: () => void }) {
  const { data, update } = useFakeStore();
  if (!stay) return null;

  const today = data.now.slice(0, 10);
  const diseases = data.diseases.filter((d) => d.patientId === stay.patientId);
  const main = diseases.find((d) => d.dpcRole === "医療資源を最も投入");
  const checks = checkCoding(main);
  const classification = classify(data.dpcClassifications, main);
  const coding = data.dpcCodings.find((c) => c.hospitalizationId === stay.id);
  const day = dayOfStay(stay.countedFrom ?? stay.admittedOn ?? today, stay.dischargedOn ?? today);
  const current = classification && periodOn(classification, day);
  // 決めるのは主治医だけ。医事課は見るだけにする（BR-173）
  const isDoctor = data.staffMembers.some((s) => s.name === data.currentStaff && s.role === "医師");
  const isLeaving = stay.status === "退院予定" || stay.status === "退院済";
  const canDecide = isDoctor && classification && !checks.some((c) => c.severity === "不可");

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="DPC 分類"
      description="点数から逆に選ばず、病名、手術、処置、副傷病の順に決めます。"
      fields={
        canDecide
          ? [
              {
                name: "feeForServiceReason",
                label: "包括にしない理由（あるときだけ）",
                type: "select",
                options: FEE_FOR_SERVICE_REASONS,
              },
            ]
          : []
      }
      initial={{ feeForServiceReason: coding?.feeForServiceReason ?? "" }}
      note={() => (
        <div className="flex flex-col gap-3">
          <ul className="divide-y rounded-lg bg-muted px-4 py-1">
            {diseases
              .filter((d) => d.dpcRole)
              .map((d) => (
                <li key={d.id} className="flex justify-between py-2">
                  <span className="font-bold">{d.displayName}</span>
                  <span className="text-muted-foreground">
                    {d.dpcRole}　{d.icd10}
                  </span>
                </li>
              ))}
          </ul>
          {checks.map((check) => (
            <Notice key={check.message} tone={check.severity === "不可" ? "problem" : "pending"}>
              {check.message}
            </Notice>
          ))}
          {classification ? (
            <>
              <p className="flex items-baseline gap-3">
                <strong className="text-lg">{classification.name}</strong>
                <span className="text-muted-foreground">{classification.code}</span>
                {coding && <span className="ml-auto text-muted-foreground">{coding.status}</span>}
              </p>
              <ol className="grid grid-cols-3 gap-2">
                {(["Ⅰ", "Ⅱ", "Ⅲ"] as const).map((name, index) => (
                  <li
                    key={name}
                    className={cn("rounded-lg bg-muted px-4 py-3", current?.name === name && "bg-accent font-bold")}
                  >
                    <p>
                      期間{name}　{index === 0 ? 1 : classification.days[index - 1] + 1}～{classification.days[index]}日
                    </p>
                    <p className="text-lg">{formatNumber(classification.points[index])}点／日</p>
                    {current?.name === name && <p className="text-xs">今日は {day} 日目</p>}
                  </li>
                ))}
              </ol>
              {!current && <Notice tone="info">期間Ⅲを過ぎたので、出来高で計算します（{day} 日目）。</Notice>}
            </>
          ) : (
            main && <Notice tone="info">見本の表に、この病名の分類がありません。出来高で計算します。</Notice>
          )}
          {!isDoctor && <Notice tone="info">分類を決めるのは主治医です。疑問があれば、医師に確かめてください。</Notice>}
        </div>
      )}
      action={canDecide ? (isLeaving ? "この分類で確定" : "この分類にする") : CLOSE}
      onSave={({ feeForServiceReason }) => {
        if (canDecide) {
          update((d) => ({
            dpcCodings: [
              ...d.dpcCodings.filter((c) => c.hospitalizationId !== stay.id),
              {
                id: coding?.id ?? nextId(d.dpcCodings),
                hospitalizationId: stay.id,
                code: classification.code,
                status: isLeaving ? "確定" : "暫定",
                feeForServiceReason: feeForServiceReason || undefined,
                by: d.currentStaff,
                at: d.now,
              },
            ],
          }));
        }
        onClose();
      }}
    />
  );
}

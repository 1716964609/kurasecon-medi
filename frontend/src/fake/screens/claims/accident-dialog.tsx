"use client";

import { FormDialog } from "@/components/form-dialog";
import { useFakeStore } from "@/fake/store";
import type { Claim } from "@/fake/types";
import { formatYen } from "@/lib/money";
import { daysIn } from "@/fake/cost-calendar";

/** D16 労災の当月の情報（UC-072） */
export function AccidentDialog({ claim, onClose }: { claim: Claim; onClose: () => void }) {
  const { data, update } = useFakeStore();
  const patient = data.patients.find((p) => p.id === claim.patientId)!;
  const accident = claim.accident;
  // 労災の 1 点の単価。非課税の医療機関では 11 円 50 銭（BR-212）
  const yenPerPoint = data.institution.isTaxExempt ? 11.5 : 12;

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="労災の当月の情報"
      description={`${patient.name}　${patient.patientNumber}`}
      fields={[
        {
          name: "outcome",
          label: "転帰",
          type: "select",
          options: ["治癒", "継続", "転医", "中止", "死亡"],
          required: true,
          width: "half",
        },
        {
          name: "type",
          label: "新継再別",
          type: "select",
          options: ["初診", "転医始診", "継続", "再発"],
          required: true,
          width: "half",
        },
        { name: "startDate", label: "療養期間の初日", type: "date", required: true, width: "half" },
        { name: "endDate", label: "療養期間の末日", type: "date", required: true, width: "half" },
        { name: "actualDays", label: "診療実日数", type: "number", unit: "日", required: true, width: "half" },
        { name: "billingCount", label: "請求回数", type: "number", unit: "回", required: true, width: "half" },
      ]}
      // 前の月から決まるものは、初めから入れておく（UC-072 の A3）
      initial={
        accident
          ? { ...accident, actualDays: String(accident.actualDays), billingCount: String(accident.billingCount) }
          : {
              outcome: "継続",
              type: "初診",
              startDate: `${claim.month}-01`,
              endDate: `${claim.month}-${daysIn(claim.month)}`,
              actualDays: String(claim.actualDays),
              billingCount: "1",
            }
      }
      validate={({ startDate, endDate }) => ({
        endDate: endDate < startDate ? "初日より前にはできません。" : undefined,
      })}
      note={() => (
        <p className="rounded-lg bg-muted px-4 py-2.5">
          {claim.totalPoints}点 × {yenPerPoint}円 ＝ <strong>{formatYen(claim.totalPoints * yenPerPoint)}</strong>
        </p>
      )}
      onSave={(values) => {
        update((d) => ({
          claims: d.claims.map((c) =>
            c.id === claim.id
              ? {
                  ...c,
                  accident: {
                    outcome: values.outcome,
                    type: values.type,
                    startDate: values.startDate,
                    endDate: values.endDate,
                    actualDays: Number(values.actualDays),
                    billingCount: Number(values.billingCount),
                  },
                }
              : c,
          ),
        }));
        onClose();
      }}
    />
  );
}

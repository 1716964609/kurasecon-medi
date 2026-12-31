import { OptionSelect } from "@/components/form";
import type { Medicine, OtcExemptReason, OtcJudgement, PregnancyAnswer } from "@/fake/types";
import { cn } from "@/lib/utils";
import { exemptReasons, isJudged } from "./prescription";

const CHOICES = [
  { result: "○", label: "○ 支払う" },
  { result: "―", label: "― 支払わない" },
] as const;

/** D09 OTC 類似薬の判断（UC-035）。決まるまでは琥珀色で示す。 */
export function OtcJudgementField({
  id,
  medicine,
  answer,
  value,
  onChange,
}: {
  id: string;
  medicine: Medicine;
  /** 今日の、妊娠と授乳の回答 */
  answer: PregnancyAnswer | undefined;
  value: OtcJudgement | undefined;
  onChange: (value: OtcJudgement) => void;
}) {
  const judged = isJudged(value);

  return (
    <div
      role="group"
      aria-label={`${medicine.name}の特別の料金`}
      className={cn("flex flex-col gap-2 rounded-lg px-3 py-2", judged ? "bg-muted" : "bg-pending-soft text-pending")}
    >
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <p className="text-[0.8125rem]">{judged ? "特別の料金" : "特別の料金の対象です。選んでください"}</p>
        <div className="ml-auto flex gap-1.5">
          {CHOICES.map(({ result, label }) => {
            const selected = value?.result === result;
            return (
              <button
                key={result}
                type="button"
                aria-pressed={selected}
                className={cn(
                  "h-7.5 rounded-full bg-background px-3.5 text-[0.8125rem] text-foreground outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
                  selected && "bg-accent font-bold text-accent-foreground hover:bg-accent",
                )}
                onClick={() => !selected && onChange({ result })}
              >
                {label}
              </button>
            );
          })}
        </div>
      </div>
      {value?.result === "―" && (
        <OptionSelect
          id={`${id}-reason`}
          label="支払わない理由"
          value={value.exemptReason ?? null}
          options={exemptReasons(medicine, answer)}
          placeholder="支払わない理由を選んでください"
          className="bg-background text-foreground"
          onChange={(reason) => onChange({ result: "―", exemptReason: (reason as OtcExemptReason) ?? undefined })}
        />
      )}
    </div>
  );
}

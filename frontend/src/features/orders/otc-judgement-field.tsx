import { OptionSelect } from "@/components/form";
import { Input } from "@/components/ui/input";
import type { OtcJudgementInput } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import { describeJudgement, exemptReasons, isJudged, type OtcCheck, type OtcMedicine } from "./otc-similar";

const CHOICES = [
  { result: "○", label: "○ 支払う" },
  { result: "―", label: "― 支払わない" },
] as const;

/** D09 OTC 類似薬の判断（UC-035）。決まるまでは琥珀色で示す。 */
export function OtcJudgementField({
  id,
  name,
  medicine,
  answer,
  value,
  onChange,
}: {
  id: string;
  /** 薬の名前 */
  name: string;
  medicine: OtcMedicine;
  /** 妊娠と授乳の、最後の回答 */
  answer: OtcCheck["pregnancyAnswer"];
  value: OtcJudgementInput | null | undefined;
  onChange: (value: OtcJudgementInput) => void;
}) {
  const judged = isJudged(value);
  const { previous, usedSince, longTermFrom, master, exemptIndications } = medicine;
  const hints = [
    previous && `前回 ${formatShortDate(previous.prescribedOn)}：${describeJudgement(previous.judgement)}`,
    usedSince && `${formatShortDate(usedSince)} から続けて使用（6 か月に達する日 ${formatShortDate(longTermFrom!)}）`,
    value?.exemptReason === "長期使用" && master.longTermCondition,
    value?.exemptReason === "OTCにない効能" && exemptIndications.map(({ indication }) => indication).join("、"),
  ].filter(Boolean);

  return (
    <div
      role="group"
      aria-label={`${name}の特別の料金`}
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
        <div className="flex flex-wrap gap-2 text-foreground">
          <OptionSelect
            id={`${id}-reason`}
            label="支払わない理由"
            value={value.exemptReason ?? null}
            options={exemptReasons(medicine, answer)}
            placeholder="支払わない理由"
            className="w-44 bg-background"
            onChange={(reason) => onChange({ ...value, exemptReason: reason as OtcJudgementInput["exemptReason"] })}
          />
          {value.exemptReason === "長期使用" && (
            <Input
              type="date"
              aria-label="お薬手帳などで確かめた、使い始めた日"
              title="お薬手帳などで確かめた、使い始めた日"
              className="w-40 bg-background"
              value={value.useStartedOn ?? ""}
              onChange={(event) => onChange({ ...value, useStartedOn: event.target.value || null })}
            />
          )}
          <Input
            aria-label="確認に使ったもの"
            placeholder="確認に使ったもの。例：お薬手帳"
            className="min-w-48 flex-1 bg-background"
            value={value.evidence ?? ""}
            onChange={(event) => onChange({ ...value, evidence: event.target.value })}
          />
        </div>
      )}
      {hints.length > 0 && <p className="text-xs text-muted-foreground">{hints.join("　")}</p>}
    </div>
  );
}

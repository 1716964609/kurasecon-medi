"use client";

import { useState } from "react";
import { CLOSE, FormDialog, type FormValues } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import type { Encounter } from "@/features/orders/order-actions";
import { JAPANESE, usePatientLanguage } from "@/features/languages/language";
import { AnswerButtons, BilingualPhrase, PatientView } from "@/features/languages/patient-view";
import { graphql } from "@/gql";
import type { CostEstimatePreviewQuery } from "@/gql/graphql";
import { formatDateTime, toLocal } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";

const PREVIEW = graphql(`
  query CostEstimatePreview($sessionId: Long, $hospitalizationId: Long, $through: Date) {
    previewCostEstimate(sessionId: $sessionId, hospitalizationId: $hospitalizationId, through: $through) {
      hasJapaneseInsurance
      insuranceName
      yenPerPoint
      points
      calculatedAmount
      burdenLimit
      contents
      problems
    }
  }
`);

const ESTIMATES = graphql(`
  query CostEstimates($patientId: Long!) {
    costEstimates(patientId: $patientId) {
      estimate {
        id
        sessionId
        hospitalizationId
        lowAmount
        highAmount
        presentedBy
        presentedAt
        answer
      }
      currentAmount
      isNearLimit
    }
  }
`);

const SAVE = graphql(`
  mutation SaveCostEstimate($input: CostEstimateInput!) {
    saveCostEstimate(input: $input) {
      isNearLimit
    }
  }
`);

const ANSWERS = ["進める", "医師と相談する", "考えたい"] as const;
type Answer = (typeof ANSWERS)[number];
type Preview = CostEstimatePreviewQuery["previewCostEstimate"];

const yen = (amount: string) => formatYen(Number(amount));

/** この受付か入院で伝えた見込み。新しい順 */
export function useEstimatesOf(patientId: number, { sessionId, hospitalizationId }: Encounter) {
  const { data } = useData(ESTIMATES, { patientId });
  return (data?.costEstimates ?? []).filter(({ estimate }) =>
    sessionId ? estimate.sessionId === sessionId : estimate.hospitalizationId === hospitalizationId,
  );
}

/** 伝えた上の額に、いまの会計が近づいたときの知らせ（UC-103 の A2） */
export function NearLimitNotice({ patientId, encounter }: { patientId: number; encounter: Encounter }) {
  const latest = useEstimatesOf(patientId, encounter)[0];
  if (!latest?.isNearLimit) return null;
  return (
    <Notice tone="pending" title="費用が、伝えた見込みに近づいています">
      いま {yen(latest.currentAmount)}　伝えた上の額 {yen(latest.estimate.highAmount)}
      <br />
      新しい見込みを、患者に伝えてください。
    </Notice>
  );
}

/** D44 費用の見込み（UC-103）。試算は会計と同じ計算で行い、会計には残さない */
export function CostEstimateDialog({
  patientId,
  encounter,
  through,
  onClose,
}: {
  patientId: number;
  encounter: Encounter;
  /** 入院で、いつまでの費用を見込むか */
  through?: string;
  onClose: () => void;
}) {
  const query = useData(PREVIEW, {
    sessionId: encounter.sessionId ?? null,
    hospitalizationId: encounter.hospitalizationId ?? null,
    through: through ?? null,
  });
  const language = usePatientLanguage(patientId).data?.patientLanguage.spokenLanguage ?? JAPANESE;
  const past = useEstimatesOf(patientId, encounter);
  const staffName = useStaffName();
  const [shown, setShown] = useState<FormValues | null>(null);
  const [wantsDoctor, setWantsDoctor] = useState(false);

  if (wantsDoctor) {
    return (
      <FormDialog
        open
        onOpenChange={(open) => !open && onClose()}
        title="医師に伝えてください"
        description="患者は、医師と相談したいと答えました。必要性とほかの方法を、医師から説明してもらいます。答えは残しました。"
        fields={[]}
        action={CLOSE}
        onSave={onClose}
      />
    );
  }
  return (
    <Loaded query={query}>
      {({ previewCostEstimate: preview }) =>
        shown ? (
          <EstimateView
            values={shown}
            preview={preview}
            patientId={patientId}
            encounter={encounter}
            language={language}
            onBack={() => setShown(null)}
            onAnswered={(answer) => (answer === "医師と相談する" ? setWantsDoctor(true) : onClose())}
          />
        ) : (
          <FormDialog
            open
            onOpenChange={(open) => !open && onClose()}
            wide
            title="費用の見込み"
            description="会計と同じ計算で試算します。会計は変わりません。"
            fields={[
              { name: "low", label: "下の額", type: "number", unit: "円", required: true, width: "half" },
              { name: "high", label: "上の額", type: "number", unit: "円", required: true, width: "half" },
              { name: "contents", label: "含まれるもの", type: "textarea", required: true, maxLength: 1000 },
            ]}
            initial={{
              low: String(Math.floor(Number(preview.calculatedAmount))),
              high: "",
              // 額には診察料か入院料も入るので、オーダーの名前だけにしない
              contents: [encounter.sessionId ? "診察" : "入院", ...preview.contents].join("\n"),
            }}
            validate={({ low, high }) => ({
              high: high && Number(high) < Number(low) ? "上の額は、下の額以上にしてください。" : undefined,
            })}
            note={() => (
              <div className="flex flex-col gap-2.5">
                <PreviewSummary preview={preview} />
                {past.length > 0 && (
                  <section className="rounded-lg bg-muted px-4 py-3">
                    <h3 className="mb-1 font-bold">前に伝えた見込み</h3>
                    <ul className="flex flex-col gap-1">
                      {past.map(({ estimate }) => (
                        <li key={estimate.id}>
                          {formatDateTime(toLocal(estimate.presentedAt))}　{yen(estimate.lowAmount)}～
                          {yen(estimate.highAmount)}　{estimate.answer}
                          <span className="ml-2 text-xs text-muted-foreground">{staffName(estimate.presentedBy)}</span>
                        </li>
                      ))}
                    </ul>
                  </section>
                )}
              </div>
            )}
            action="患者に見せる"
            onSave={setShown}
          />
        )
      }
    </Loaded>
  );
}

function PreviewSummary({ preview }: { preview: Preview }) {
  const { insuranceName, yenPerPoint, points, calculatedAmount, burdenLimit, problems } = preview;
  return (
    <>
      <dl className="grid grid-cols-[8rem_1fr] gap-y-1.5 rounded-lg bg-muted px-4 py-3">
        <dt className="text-muted-foreground">保険</dt>
        <dd>{insuranceName}</dd>
        <dt className="text-muted-foreground">点数と単価</dt>
        <dd>
          {formatNumber(Number(points))}点　1 点 {yen(yenPerPoint)}
        </dd>
        <dt className="text-muted-foreground">患者が払う額</dt>
        <dd className="font-bold">{yen(calculatedAmount)}</dd>
        {burdenLimit && (
          <>
            <dt className="text-muted-foreground">ひと月の上限</dt>
            <dd>{yen(burdenLimit)}（高額療養費）</dd>
          </>
        )}
      </dl>
      {problems.map((problem) => (
        <Notice key={problem} tone="pending">
          {problem}
        </Notice>
      ))}
    </>
  );
}

/** 患者に見せて、答えをもらう（手順 4～7） */
function EstimateView({
  values: { low, high, contents },
  preview,
  patientId,
  encounter,
  language,
  onBack,
  onAnswered,
}: {
  values: FormValues;
  preview: Preview;
  patientId: number;
  encounter: Encounter;
  language: string;
  onBack: () => void;
  onAnswered: (answer: Answer) => void;
}) {
  const act = useAction();
  const { reasons, submit } = useSubmit();
  return (
    <PatientView title="費用の見込み" language={language} onClose={onBack}>
      <p className="text-5xl font-bold tabular-nums">
        {formatYen(Number(low))} ～ {formatYen(Number(high))}
      </p>
      <BilingualPhrase name="変わることがある" language={language} />
      <section className="rounded-2xl bg-muted px-8 py-6">
        <BilingualPhrase name="含まれるもの" language={language} />
        <ul className="mt-3 flex flex-col gap-2">
          {contents
            .split("\n")
            .filter((line) => line.trim())
            .map((line, i) => (
              <li key={i}>
                {line === "診察" || line === "入院" ? <BilingualPhrase name={line} language={language} /> : line}
              </li>
            ))}
        </ul>
      </section>
      <BilingualPhrase name="支払い" language={language} />
      <Refusal reasons={reasons} />
      <div className="mt-auto">
        <AnswerButtons
          label="患者の答え"
          answers={ANSWERS}
          language={language}
          onAnswer={(answer) =>
            submit(async () => {
              await act(SAVE, {
                input: {
                  patientId,
                  sessionId: encounter.sessionId ?? null,
                  hospitalizationId: encounter.hospitalizationId ?? null,
                  calculatedAmount: preview.calculatedAmount,
                  lowAmount: low,
                  highAmount: high,
                  contents,
                  language,
                  answer,
                },
              });
              onAnswered(answer);
            })
          }
        />
      </div>
    </PatientView>
  );
}

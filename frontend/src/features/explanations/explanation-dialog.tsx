"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import type { Encounter } from "@/features/orders/order-actions";
import { JAPANESE, LANGUAGE_NAMES, usePatientLanguage } from "@/features/languages/language";
import { graphql } from "@/gql";
import { useAction } from "@/lib/query";
import {
  INTERPRETATIONS,
  needsReason,
  textIn,
  useExplanationForms,
  type ExplanationForm,
  type Interpretation,
} from "./explanation";

const START = graphql(`
  mutation StartExplanation($input: ExplanationStartInput!) {
    startExplanation(input: $input) {
      ...ExplanationRecordFields
    }
  }
`);

const SELF = "本人";

/** D42 説明する（UC-101 の手順 1～4）。始めると下書きができ、続きは ExplanationAnswer で書く */
export function StartExplanationDialog({
  patientId,
  encounter,
  onStarted,
  onClose,
}: {
  patientId: number;
  encounter: Encounter;
  onStarted: (recordId: number) => void;
  onClose: () => void;
}) {
  const act = useAction();
  const forms = useExplanationForms();
  const language = usePatientLanguage(patientId);
  const data = forms.data && language.data && { forms: forms.data, language: language.data.patientLanguage };

  return (
    <Loaded query={{ data, error: forms.error ?? language.error, refetch: forms.refetch }}>
      {({ forms: { explanationForms }, language: { spokenLanguage } }) => {
        const usable = explanationForms.filter(({ state }) => state === "使用中");
        const formOf = (values: FormValues) => usable.find(({ form }) => String(form.id) === values.formId);
        return (
          <FormDialog
            open
            onOpenChange={(open) => !open && onClose()}
            wide
            title="説明する"
            description="始めた日時は、サーバーの時計で記録します。"
            fields={[
              {
                name: "formId",
                label: "説明文書",
                type: "select",
                required: true,
                options: usable.map(({ form }) => ({
                  value: String(form.id),
                  label: `${form.name}（第 ${form.version} 版）${form.isImportant ? "　大事な説明" : ""}`,
                })),
              },
              {
                name: "language",
                label: "使う言語",
                type: "select",
                options: [JAPANESE, ...LANGUAGE_NAMES],
                required: true,
                width: "half",
              },
              { name: "listener", label: "説明する相手（本人、または関係と氏名）", required: true, width: "half" },
              {
                name: "interpretation",
                label: "訳す人",
                type: "select",
                options: INTERPRETATIONS,
                required: true,
                width: "half",
              },
              {
                name: "interpreterName",
                label: "訳す人の氏名か、会社と番号",
                width: "half",
                when: ({ interpretation }) => interpretation !== "通訳なし",
              },
              {
                name: "interpretationReason",
                label: "医療通訳を使わない理由と、患者との関係",
                type: "textarea",
                required: true,
                maxLength: 500,
                when: (values) => needsReason(!!formOf(values)?.form.isImportant, values.interpretation),
              },
              { name: "isLateEntry", label: "もう終わった説明を、後から記録する", type: "check" },
            ]}
            initial={{
              formId: "",
              language: spokenLanguage ?? JAPANESE,
              listener: SELF,
              interpretation: spokenLanguage ? "医療通訳（電話）" : "通訳なし",
            }}
            note={(values) => <StartNote form={formOf(values)} values={values} hasForms={usable.length > 0} />}
            action="始める"
            onSave={async (values) => {
              const { startExplanation } = await act(START, {
                input: {
                  patientId,
                  sessionId: encounter.sessionId ?? null,
                  hospitalizationId: encounter.hospitalizationId ?? null,
                  explanationFormId: Number(values.formId),
                  language: values.language,
                  listener: values.listener,
                  interpretation: values.interpretation as Interpretation,
                  interpreterName: values.interpreterName || null,
                  interpretationReason: values.interpretationReason || null,
                  isLateEntry: values.isLateEntry === YES,
                },
              });
              onStarted(startExplanation.record.id);
            }}
          />
        );
      }}
    </Loaded>
  );
}

function StartNote({
  form,
  values: { language, interpretation },
  hasForms,
}: {
  form: ExplanationForm | undefined;
  values: FormValues;
  hasForms: boolean;
}) {
  if (!hasForms)
    return <Notice tone="pending">使える説明文書がありません。設定の「説明文書」で登録してください。</Notice>;
  const languages = form?.texts.filter(({ status }) => status === "承認済").map((text) => text.language) ?? [];
  return (
    <div className="flex flex-col gap-2.5 empty:hidden">
      {form && language !== JAPANESE && !textIn(form, language) && (
        <Notice tone="pending" title={`この文書には、${language}の文がありません`}>
          使えるのは、{languages.join("、")}
          です。患者が読める言語を選ぶか、電話通訳などで伝え、訳した内容を書き足してください。
        </Notice>
      )}
      {needsReason(!!form?.form.isImportant, interpretation) && (
        <Notice tone="pending" title="大事な説明です">
          {interpretation === "翻訳機器"
            ? "翻訳機器だけでは確定できません。医療通訳を頼んでください。命に関わる急ぎの場合は、理由を書いて先に進み、後で、訳を人に確かめてもらってください。"
            : "電話などの医療通訳を勧めます。未成年の子どもには、命に関わる急ぎの場合のほかは訳させないでください。"}
        </Notice>
      )}
      {interpretation === "翻訳機器" && !form?.form.isImportant && (
        <Notice tone="info">
          訳した文をもう一度日本語に訳し直し、意味が変わっていないことを確かめて、書き足してください。
        </Notice>
      )}
    </div>
  );
}

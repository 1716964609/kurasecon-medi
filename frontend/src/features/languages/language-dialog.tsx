"use client";

import { useState } from "react";
import { FormDialog, YES } from "@/components/form-dialog";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import { useAction } from "@/lib/query";
import { cn } from "@/lib/utils";
import { LANGUAGES, langOf, type PatientLanguage } from "./language";
import { PHRASES } from "./phrases";
import { PatientView } from "./patient-view";

const SAVE_LANGUAGE = graphql(`
  mutation SavePatientLanguage($patientId: Long!, $input: PatientLanguageInput!) {
    savePatientLanguage(patientId: $patientId, input: $input) {
      ...PatientLanguageFields
    }
  }
`);

/** 話せる言語、通訳の要否、配慮してほしいこと（UC-099 の手順 5、6） */
export function LanguageDialog({ language, onClose }: { language: PatientLanguage; onClose: () => void }) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="言語と配慮"
      description="国籍や氏名から決めつけず、本人に聞いてください。"
      fields={[
        {
          name: "spokenLanguage",
          label: "話せる言語",
          type: "custom",
          render: ({ value, onChange }) => <LanguagePicker value={value} onChange={onChange} />,
        },
        { name: "needsInterpreter", label: "通訳が必要", type: "check" },
        {
          name: "careRequest",
          label: "配慮してほしいこと（本人が言ったことだけ）",
          type: "textarea",
          maxLength: 500,
          placeholder: "例：豚肉を食べない。診察は女性の医師を希望",
        },
      ]}
      initial={{
        spokenLanguage: language.spokenLanguage ?? "",
        needsInterpreter: language.needsInterpreter ? YES : "",
        careRequest: language.careRequest ?? "",
      }}
      onSave={async (values) => {
        await act(SAVE_LANGUAGE, {
          patientId: language.patientId,
          input: {
            spokenLanguage: values.spokenLanguage || null,
            needsInterpreter: values.needsInterpreter === YES,
            careRequest: values.careRequest || null,
          },
        });
        onClose();
      }}
    />
  );
}

/** 職員が選ぶほか、患者に一覧を見せて、指でさしてもらえる */
function LanguagePicker({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const [isShowing, setIsShowing] = useState(false);
  return (
    <div className="flex items-center gap-3">
      <span lang={langOf(value)} className="flex h-9.5 flex-1 items-center rounded-lg bg-muted px-3 font-medium">
        {value ? `${value}　${LANGUAGES.find(({ name }) => name === value)?.own ?? ""}` : "登録なし（日本語）"}
      </span>
      {value && (
        <Button variant="ghost" size="sm" onClick={() => onChange("")}>
          消す
        </Button>
      )}
      <Button variant="secondary" size="sm" onClick={() => setIsShowing(true)}>
        患者に選んでもらう
      </Button>
      {isShowing && (
        <PatientView title="言語" onClose={() => setIsShowing(false)}>
          <ul className="flex flex-wrap gap-x-8 gap-y-1 text-lg text-muted-foreground">
            <li lang="en">{PHRASES.言語.英語}</li>
            <li lang="zh-Hans">{PHRASES.言語["中国語（簡体）"]}</li>
            <li lang="zh-Hant">{PHRASES.言語["中国語（繁体）"]}</li>
          </ul>
          <div className="grid grid-cols-3 gap-4">
            {LANGUAGES.map(({ name, own, code }) => (
              <button
                key={name}
                type="button"
                className={cn(
                  "flex min-h-24 flex-col items-center justify-center rounded-2xl bg-secondary px-4 outline-none hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring",
                  value === name && "bg-primary text-primary-foreground hover:bg-primary",
                )}
                onClick={() => {
                  onChange(name);
                  setIsShowing(false);
                }}
              >
                <span lang={code} className="text-2xl font-bold">
                  {own}
                </span>
                <span className="text-base">{name}</span>
              </button>
            ))}
          </div>
        </PatientView>
      )}
    </div>
  );
}

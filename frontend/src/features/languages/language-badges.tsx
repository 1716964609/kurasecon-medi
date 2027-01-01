"use client";

import { LanguagesIcon } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { usePatientLanguage, type PatientLanguage } from "./language";

/** 氏名の横に出す、言語と通訳の印。言葉の登録がない患者には、何も出さない（NFR-065） */
export function LanguageBadges({ language }: { language: PatientLanguage | undefined }) {
  if (!language) return null;
  return (
    <>
      {language.spokenLanguage && (
        <Badge variant="secondary">
          <LanguagesIcon aria-hidden />
          {language.spokenLanguage}
        </Badge>
      )}
      {language.needsInterpreter && <Badge variant="pending">通訳が必要</Badge>}
    </>
  );
}

/** 患者の帯に出すもの。同意していない説明も、ここで知らせる（UC-101 の A5） */
export function PatientLanguageBadges({ patientId }: { patientId: number }) {
  const language = usePatientLanguage(patientId).data?.patientLanguage;
  return (
    <>
      <LanguageBadges language={language} />
      {language?.unagreedExplanations.map((name) => (
        <Badge key={name} variant="problem">
          同意していない：{name}
        </Badge>
      ))}
    </>
  );
}

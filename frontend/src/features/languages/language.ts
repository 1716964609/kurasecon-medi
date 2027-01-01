import { graphql } from "@/gql";
import type { PatientLanguageFieldsFragment } from "@/gql/graphql";
import { useData } from "@/lib/query";

graphql(`
  fragment PatientLanguageFields on PatientLanguage {
    patientId
    spokenLanguage
    needsInterpreter
    careRequest
    names {
      id
      kind
      name
      source
      confirmedBy
      confirmedAt
    }
    suggestedName
    unagreedExplanations
  }
`);

const PATIENT_LANGUAGE = graphql(`
  query PatientLanguage($patientId: Long!) {
    patientLanguage(patientId: $patientId) {
      ...PatientLanguageFields
    }
  }
`);

const PATIENT_LANGUAGES = graphql(`
  query PatientLanguages($patientIds: [Long!]!) {
    patientLanguages(patientIds: $patientIds) {
      ...PatientLanguageFields
    }
  }
`);

export type PatientLanguage = PatientLanguageFieldsFragment;

export const usePatientLanguage = (patientId: number) => useData(PATIENT_LANGUAGE, { patientId });

/** 一覧に出す患者の言語。言葉に困らない患者は入らない（NFR-065） */
export function usePatientLanguages(patientIds: number[]) {
  const ids = [...new Set(patientIds)].toSorted((a, b) => a - b);
  const { data } = useData(PATIENT_LANGUAGES, { patientIds: ids }, { enabled: ids.length > 0 });
  return new Map(data?.patientLanguages.map((language) => [language.patientId, language]));
}

/** 患者が指でさして選べるように、その言語での呼び名も持つ */
export const LANGUAGES = [
  { name: "英語", own: "English", code: "en" },
  { name: "中国語（簡体）", own: "简体中文", code: "zh-Hans" },
  { name: "中国語（繁体）", own: "繁體中文", code: "zh-Hant" },
  { name: "韓国語", own: "한국어", code: "ko" },
  { name: "ベトナム語", own: "Tiếng Việt", code: "vi" },
  { name: "ネパール語", own: "नेपाली", code: "ne" },
  { name: "タガログ語", own: "Tagalog", code: "tl" },
  { name: "ポルトガル語", own: "Português", code: "pt" },
  { name: "スペイン語", own: "Español", code: "es" },
  { name: "インドネシア語", own: "Bahasa Indonesia", code: "id" },
  { name: "タイ語", own: "ภาษาไทย", code: "th" },
  { name: "ミャンマー語", own: "မြန်မာဘာသာ", code: "my" },
  { name: "ロシア語", own: "Русский", code: "ru" },
] as const;

export const JAPANESE = "日本語";
export const LANGUAGE_NAMES = LANGUAGES.map(({ name }) => name as string);

/** HTML の lang。字の形と読み上げが、その言語のものになる */
export const langOf = (name: string) => LANGUAGES.find((language) => language.name === name)?.code ?? "ja";

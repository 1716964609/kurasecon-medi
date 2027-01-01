import { graphql } from "@/gql";
import type { ExplanationFormFieldsFragment, ExplanationRecordFieldsFragment } from "@/gql/graphql";
import { useData } from "@/lib/query";

graphql(`
  fragment ExplanationFormFields on ExplanationFormView {
    form {
      id
      name
      version
      isImportant
      questions
      registeredBy
      approvedBy
      validFrom
      validTo
    }
    texts {
      id
      language
      content
      origin
      backTranslation
      status
    }
    state
    usedCount
    problems
  }
`);

graphql(`
  fragment ExplanationRecordFields on ExplanationRecordView {
    record {
      id
      patientId
      sessionId
      hospitalizationId
      explanationFormId
      explainedBy
      listener
      language
      interpretation
      interpreterName
      interpretationReason
      shownJapanese
      shownTranslation
      addedText
      patientWords
      understanding
      decision
      decisionReason
      signatureFileId
      startedAt
      endedAt
      isLateEntry
      status
      previousRecordId
      correctionReason
    }
    formName
    formVersion
    isImportant
    questions
    missing
  }
`);

const EXPLANATION_FORMS = graphql(`
  query ExplanationForms {
    explanationForms {
      ...ExplanationFormFields
    }
  }
`);

const EXPLANATION_RECORDS = graphql(`
  query ExplanationRecords($patientId: Long!) {
    explanationRecords(patientId: $patientId) {
      ...ExplanationRecordFields
    }
  }
`);

export type ExplanationForm = ExplanationFormFieldsFragment;
export type ExplanationRecord = ExplanationRecordFieldsFragment;
export type Interpretation = ExplanationRecord["record"]["interpretation"];

export const useExplanationForms = () => useData(EXPLANATION_FORMS, {});
export const useExplanationRecords = (patientId: number) => useData(EXPLANATION_RECORDS, { patientId });

/** BR-468 */
export const INTERPRETATIONS: Interpretation[] = [
  "医療通訳（対面）",
  "医療通訳（電話）",
  "医療通訳（ビデオ）",
  "院内の職員",
  "家族や知人",
  "翻訳機器",
  "通訳なし",
];

/** 大事な説明で、医療通訳を使わない理由が要るもの（UC-101 の A2、A3） */
export const needsReason = (isImportant: boolean, interpretation: string) =>
  isImportant && ["家族や知人", "翻訳機器"].includes(interpretation);

/** その言語で見せられる文。承認されたものだけを使う */
export const textIn = ({ texts }: ExplanationForm, language: string) =>
  texts.find((text) => text.language === language && text.status === "承認済");

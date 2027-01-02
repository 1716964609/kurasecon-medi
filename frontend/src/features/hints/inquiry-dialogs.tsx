"use client";

import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { withoutRuleNumbers } from "@/lib/api";
import { formatShortDate } from "@/lib/format";
import { useDoctors } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import {
  INQUIRY_DRAFT,
  QUESTION_TYPES,
  QUESTIONS,
  questionOf,
  REPLY_ANSWERS,
  REPLY_INQUIRY,
  SEND_INQUIRY,
  type InquiryView,
} from "./inquiry";

type QuestionType = InquiryView["inquiry"]["questionType"];

type Draft = {
  title: string;
  subject: string;
  source: string | null;
  doctorId: number;
  dueOn: string;
  latestDueOn: string | null;
  sentCount: number;
};

/** D38 医師への確認。会計の問題から、質問を送る（UC-092） */
export function AskDialog({ problemReportId, onClose }: { problemReportId: number; onClose: () => void }) {
  const act = useAction();
  const draft = useData(INQUIRY_DRAFT, { problemReportId }).data?.calculationInquiryDraft;
  if (!draft) return null;
  return (
    <QuestionForm
      draft={{ ...draft, title: `${draft.patient.name}　${formatShortDate(draft.serviceDate)} の診療` }}
      onSend={(input) => act(SEND_INQUIRY, { input: { ...input, problemReportId } })}
      onClose={onClose}
    />
  );
}

/** もう一度聞く、または別の医師に聞く（UC-092 の A2、A3） */
export function AskAgainDialog({ view, onClose }: { view: InquiryView; onClose: () => void }) {
  const act = useAction();
  const { inquiry, patient, source } = view;
  return (
    <QuestionForm
      draft={{
        title: `${patient.name}　${formatShortDate(inquiry.serviceDate)} の診療`,
        subject: inquiry.subject,
        source,
        doctorId: inquiry.doctorId,
        dueOn: inquiry.dueOn,
        latestDueOn: null,
        sentCount: 0,
      }}
      previous={view}
      onSend={(input) => act(SEND_INQUIRY, { input: { ...input, previousInquiryId: inquiry.id } })}
      onClose={onClose}
    />
  );
}

function QuestionForm({
  draft,
  previous,
  onSend,
  onClose,
}: {
  draft: Draft;
  previous?: InquiryView;
  onSend: (input: {
    questionType: QuestionType;
    question: string | null;
    doctorId: number;
    dueOn: string;
  }) => Promise<unknown>;
  onClose: () => void;
}) {
  const doctors = useDoctors(draft.dueOn);
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={previous ? "もう一度、医師に確認" : "医師に確認"}
      description={draft.title}
      fields={[
        {
          name: "questionType",
          label: "聞くこと",
          type: "select",
          options: QUESTION_TYPES,
          required: true,
        },
        {
          name: "question",
          label: "質問",
          type: "textarea",
          required: true,
          maxLength: 1000,
          when: ({ questionType }) => questionType === "その他",
        },
        {
          name: "note",
          label: "書き足すこと",
          type: "textarea",
          maxLength: 1000,
          when: ({ questionType }) => questionType !== "その他",
        },
        { name: "doctorId", label: "医師", type: "search", options: doctors, required: true, width: "half" },
        { name: "dueOn", label: "返事の期限", type: "date", required: true, width: "half" },
      ]}
      initial={{
        questionType: previous?.inquiry.questionType ?? QUESTION_TYPES[0],
        doctorId: String(draft.doctorId),
        dueOn: draft.dueOn,
      }}
      validate={({ dueOn }) => ({
        dueOn:
          draft.latestDueOn && dueOn > draft.latestDueOn
            ? `レセプトの締切に間に合うように、${formatShortDate(draft.latestDueOn)} までの日を選んでください。`
            : undefined,
      })}
      note={({ questionType }) => (
        <>
          <Notice tone="info" title={withoutRuleNumbers(draft.subject)}>
            {QUESTIONS[questionType as QuestionType]}
            {draft.source && <span className="block text-xs">根拠　{draft.source}</span>}
          </Notice>
          {draft.sentCount > 0 && (
            <p className="text-xs text-muted-foreground">
              この 3 か月に、同じ内容を {draft.sentCount} 件送っています。算定ナビで、診察中に知らせることもできます。
            </p>
          )}
        </>
      )}
      action="送る"
      onSave={async ({ questionType, question, note, doctorId, dueOn }) => {
        await onSend({
          questionType: questionType as QuestionType,
          question: (questionType === "その他" ? question : note)?.trim() || null,
          doctorId: Number(doctorId),
          dueOn,
        });
        onClose();
      }}
    />
  );
}

/** 医師が答える。答えだけでは算定できないので、記録の要るものは先に直す（BR-418） */
export function ReplyDialog({ view, onClose }: { view: InquiryView; onClose: () => void }) {
  const act = useAction();
  const { inquiry, patient, requestedByName } = view;
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="医事課に答える"
      description={`${patient.name}　${formatShortDate(inquiry.serviceDate)} の診療　${requestedByName} さんから`}
      fields={[
        { name: "answer", label: "答え", type: "select", options: REPLY_ANSWERS, required: true },
        { name: "reply", label: "書き足すこと", type: "textarea", maxLength: 1000 },
      ]}
      note={() => (
        <Notice tone="info" title={withoutRuleNumbers(inquiry.subject)}>
          <span className="whitespace-pre-wrap">{questionOf(inquiry)}</span>
          <span className="block text-xs">
            記載が必要な項目は、診療録に書いてから答えてください。この答えは、診療録の代わりになりません。
          </span>
        </Notice>
      )}
      action="答える"
      onSave={async ({ answer, reply }) => {
        await act(REPLY_INQUIRY, {
          id: inquiry.id,
          answer: answer as (typeof REPLY_ANSWERS)[number],
          reply: reply?.trim() || null,
        });
        onClose();
      }}
    />
  );
}

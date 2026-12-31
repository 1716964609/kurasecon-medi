import { graphql } from "@/gql";
import type { InquiryFieldsFragment } from "@/gql/graphql";
import { useData } from "@/lib/query";

graphql(`
  fragment InquiryFields on CalculationInquiryView {
    doctorName
    requestedByName
    repliedByName
    sessionId
    hospitalizationId
    source
    overdueDays
    patient {
      id
      patientNumber
      name
    }
    inquiry {
      id
      sessionAccountingId
      costCalendarId
      serviceDate
      subject
      questionType
      question
      requestedAt
      doctorId
      dueOn
      status
      answer
      reply
      repliedAt
    }
  }
`);

const INQUIRIES = graphql(`
  query Inquiries(
    $statuses: [CalculationInquiryStatus!]
    $doctorId: Long
    $sessionAccountingId: Long
    $costCalendarId: Long
  ) {
    calculationInquiries(
      statuses: $statuses
      doctorId: $doctorId
      sessionAccountingId: $sessionAccountingId
      costCalendarId: $costCalendarId
    ) {
      ...InquiryFields
    }
  }
`);

export const INQUIRY_DRAFT = graphql(`
  query InquiryDraft($problemReportId: Long!) {
    calculationInquiryDraft(problemReportId: $problemReportId) {
      serviceDate
      subject
      source
      doctorId
      dueOn
      latestDueOn
      sentCount
      patient {
        name
        patientNumber
      }
    }
  }
`);

export const SEND_INQUIRY = graphql(`
  mutation SendInquiry($input: CalculationInquiryInput!) {
    sendCalculationInquiry(input: $input) {
      ...InquiryFields
    }
  }
`);

export const REPLY_INQUIRY = graphql(`
  mutation ReplyInquiry($id: Long!, $answer: CalculationInquiryAnswer!, $reply: String) {
    replyCalculationInquiry(id: $id, answer: $answer, reply: $reply) {
      ...InquiryFields
    }
  }
`);

export const FINISH_INQUIRY = graphql(`
  mutation FinishInquiry($id: Long!) {
    finishCalculationInquiry(id: $id) {
      ...InquiryFields
    }
  }
`);

export const CANCEL_INQUIRY = graphql(`
  mutation CancelInquiry($id: Long!) {
    cancelCalculationInquiry(id: $id) {
      ...InquiryFields
    }
  }
`);

export type InquiryView = InquiryFieldsFragment;
type Inquiry = InquiryView["inquiry"];

/** 聞いてよいこと。書き方や病名は頼まない（BR-417） */
export const QUESTIONS = {
  行ったかどうか: "この診療を行いましたか。",
  診断したものがあるか: "この診療に対応する、診断した傷病名はありますか。",
  記録のどこにあるか: "必要な記載は、記録のどこにありますか。",
  その他: "",
} as const satisfies Record<Inquiry["questionType"], string>;
export const QUESTION_TYPES = Object.keys(QUESTIONS) as Inquiry["questionType"][];

export const REPLY_ANSWERS = [
  "記録を直した",
  "行っていない",
  "当てはまらない",
  "書いてある",
] as const satisfies NonNullable<Inquiry["answer"]>[];

/** 画面に出す質問。決まった質問に、書き足した文を続ける */
export const questionOf = ({ questionType, question }: Inquiry) =>
  [QUESTIONS[questionType], question].filter(Boolean).join("");

export const OPEN_STATUSES = ["返事待ち", "返事あり"] as const satisfies Inquiry["status"][];

type Target = { sessionAccountingId: number } | { costCalendarId: number };

/** 一つの会計で聞いたこと。取り消したものは出さない */
export const useAccountingInquiries = (target: Target, enabled: boolean) =>
  useData(INQUIRIES, { statuses: ["返事待ち", "返事あり", "完了"], ...target }, { enabled, pollSeconds: 30 }).data
    ?.calculationInquiries ?? [];

/** 終わっていない依頼。返事の期限が近い順に届く（FR-166） */
export const useOpenInquiries = (enabled = true) =>
  useData(INQUIRIES, { statuses: [...OPEN_STATUSES] }, { enabled, pollSeconds: 30 });

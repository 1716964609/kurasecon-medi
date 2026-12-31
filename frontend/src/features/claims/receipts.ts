import { graphql } from "@/gql";
import type { ReceiptFieldsFragment, ReceiptProblemFieldsFragment } from "@/gql/graphql";

// レセプト一覧、請求ファイル、審査の通知で共通に使う、レセプトの形

graphql(`
  fragment ReceiptProblemFields on ReceiptProblem {
    kind
    message
    blocksClaim
  }
`);

graphql(`
  fragment ReceiptFields on ReceiptView {
    claimMonth
    insuranceName
    payer
    specialNotes
    patient {
      id
      patientNumber
      name
      kana
    }
    problems {
      ...ReceiptProblemFields
    }
    receipt {
      id
      scope
      status
      treatmentMonth
      periodStart
      periodEnd
      actualDays
      totalPoints
      insuranceCombinationId
    }
  }
`);

/** 保留と解除（UC-070） */
export const HOLD = graphql(`
  mutation HoldReceipt($id: Long!) {
    holdReceipt(id: $id) {
      claimMonth
    }
  }
`);

export const PAYERS = ["社会保険", "国民健康保険", "労災"] as const;
export const PURPOSES = ["請求用", "点検用"] as const;

export type ReceiptRow = ReceiptFieldsFragment;
export type ReceiptProblem = ReceiptProblemFieldsFragment;

export const isHeld = ({ receipt }: { receipt: Pick<ReceiptRow["receipt"], "status"> }) =>
  receipt.status === "請求保留" || receipt.status === "システム保留";

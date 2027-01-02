import { graphql } from "@/gql";

/** 医師のオーダーを、実施する職員が受諾する（UC-046） */
export const ACCEPT = graphql(`
  mutation AcceptOrders($ids: [Long!]!) {
    acceptOrders(ids: $ids) {
      doctorName
    }
  }
`);

/** 職員が入力したオーダーと、変えた診療録と傷病名を、まとめて承認する（UC-046 の A2） */
export const APPROVE_ALL = graphql(`
  mutation ApproveAll($orderIds: [Long!]!, $confirmationRequestIds: [Long!]!) {
    approveAll(orderIds: $orderIds, confirmationRequestIds: $confirmationRequestIds) {
      orders
      confirmations
    }
  }
`);

/** 職員の変更を破棄し、変更する前に戻す（UC-046 の A1） */
export const DISCARD_CHANGE = graphql(`
  mutation DiscardChange($id: Long!) {
    decideConfirmation(id: $id, isApproved: false) {
      id
    }
  }
`);

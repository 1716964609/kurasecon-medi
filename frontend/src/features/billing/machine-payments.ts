import { graphql } from "@/gql";

/** 自動精算機に送って、まだ領収を登録していない請求（UC-061 の A2） */
export const PENDING_PAYMENTS = graphql(`
  query PendingMachinePayments {
    pendingMachinePayments {
      sentAmount
      sentAt
      paidAmount
      patient {
        id
        patientNumber
        name
        kana
      }
      invoice {
        ...InvoiceFields
      }
    }
  }
`);

/** 患者が支払うと、精算機の側だけが変わる。画面でも気付けるように、この間隔で読み直す */
export const MACHINE_POLL_SECONDS = 5;

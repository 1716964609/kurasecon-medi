import { graphql } from "@/gql";

// 入院の請求を作り、確かめ、取り消す操作。入院計算とコストカレンダーで使う（UC-066）

export const CREATE_INVOICE = graphql(`
  mutation CreateInpatientInvoice($calendarId: Long!, $overriddenAmount: Decimal, $overriddenMealAmount: Decimal) {
    createInpatientInvoice(
      costCalendarId: $calendarId
      overriddenAmount: $overriddenAmount
      overriddenMealAmount: $overriddenMealAmount
    ) {
      calendar {
        id
      }
    }
  }
`);

export const CONFIRM_INVOICES = graphql(`
  mutation ConfirmInpatientInvoices($ids: [Long!]!) {
    confirmInpatientInvoices(invoiceIds: $ids) {
      calendar {
        id
      }
    }
  }
`);

export const CANCEL_INVOICE = graphql(`
  mutation CancelInpatientInvoice($id: Long!) {
    cancelInpatientInvoice(invoiceId: $id) {
      calendar {
        id
      }
    }
  }
`);

export const PRINT_INVOICES = graphql(`
  mutation PrintInpatientInvoices($ids: [Long!]!) {
    printInpatientInvoices(invoiceIds: $ids) {
      skippedInvoiceIds
      documents {
        ...InpatientDocument
      }
    }
  }
`);

export const DRAFT = "作成済（未確定）";

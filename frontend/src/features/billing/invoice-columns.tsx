import type { Column } from "@/components/data-table";
import { Badge } from "@/components/ui/badge";
import type { InvoiceFieldsFragment } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";

type WithInvoice = { invoice: InvoiceFieldsFragment | null };

/** 請求の行に共通の、請求額から状態まで。請求がまだない行にも使う */
export const invoiceColumns = <Row extends WithInvoice>(): Column<Row>[] => [
  {
    header: "請求日",
    width: "w-26",
    cell: ({ invoice }) => (invoice ? formatShortDate(invoice.invoice.issuedOn) : "―"),
  },
  { header: "請求額", width: "w-26", align: "right", cell: ({ invoice }) => yen(invoice?.amount) },
  {
    header: "領収額",
    width: "w-26",
    align: "right",
    cell: ({ invoice }) => (
      <>
        {yen(invoice?.paidAmount)}
        {Number(invoice?.insurerPaidAmount) > 0 && (
          <span className="block text-xs text-muted-foreground">保険会社 {yen(invoice?.insurerPaidAmount)}</span>
        )}
      </>
    ),
  },
  {
    header: "差額",
    width: "w-32",
    align: "right",
    cell: ({ invoice }) =>
      !invoice ? (
        "―"
      ) : invoice.invoice.excludedFromCollection ? (
        <Badge variant="outline">回収対象外</Badge>
      ) : invoice.balanceKind === "なし" ? (
        <Badge variant="done">領収済み</Badge>
      ) : (
        <span className="font-bold text-problem">
          {invoice.balanceKind} {formatYen(Math.abs(Number(invoice.balance)))}
        </span>
      ),
  },
];

const yen = (value: string | undefined) => (value === undefined ? "―" : formatYen(Number(value)));

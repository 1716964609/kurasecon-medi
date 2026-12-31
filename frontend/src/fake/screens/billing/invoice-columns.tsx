import type { Column } from "@/components/data-table";
import { Badge } from "@/components/ui/badge";
import type { Invoice } from "@/fake/types";
import { formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { balanceOf, collectionState, invoiceTotal, paidAmount, type CollectionState } from "./amounts";

const STATE_VARIANT = {
  未収: "problem",
  過入: "pending",
  領収済: "done",
  回収しない: "secondary",
} as const satisfies Record<CollectionState, string>;

/** 請求の一覧の列。S10 と S21 で同じものを使う */
export const INVOICE_COLUMNS: Column<Invoice>[] = [
  { header: "請求日", width: "w-24", cell: (invoice) => formatShortDate(invoice.billedOn) },
  { header: "請求額", width: "w-24", align: "right", cell: (invoice) => formatYen(invoiceTotal(invoice)) },
  { header: "領収額", width: "w-24", align: "right", cell: (invoice) => formatYen(paidAmount(invoice)) },
  {
    header: "残り",
    width: "w-24",
    align: "right",
    cell: (invoice) => {
      const balance = balanceOf(invoice);
      return balance === 0 ? "―" : balance > 0 ? formatYen(balance) : `過入 ${formatYen(-balance)}`;
    },
  },
  {
    header: "状態",
    width: "w-36",
    cell: (invoice) => {
      const state = collectionState(invoice);
      return (
        <span className="flex gap-1.5">
          <Badge variant={STATE_VARIANT[state]}>{state}</Badge>
          {invoice.status === "請求後変更" && <Badge variant="pending">変更あり</Badge>}
        </span>
      );
    },
  },
];

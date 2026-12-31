"use client";

import { FormDialog } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { ExportInvoiceBalancesQueryVariables } from "@/gql/graphql";
import { downloadCsvText } from "@/lib/download";
import { addMonths } from "@/lib/format";
import { useAction } from "@/lib/query";

const EXPORT = graphql(`
  query ExportInvoiceBalances($scope: CollectionScope!, $from: Date!, $to: Date!) {
    exportInvoiceBalances(scope: $scope, from: $from, to: $to)
  }
`);

export type Scope = ExportInvoiceBalancesQueryVariables["scope"];

/** 未収と過入の一覧を CSV にする */
export function ExportDialog({ scope, today, onClose }: { scope: Scope; today: string; onClose: () => void }) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="未収と過入を CSV に出力"
      description={`請求日がこの期間にある、${scope}の未収か過入の請求を出力します。回収対象外の請求は入りません。`}
      fields={[
        { name: "from", label: "この日から", type: "date", required: true, width: "half" },
        { name: "to", label: "この日まで", type: "date", required: true, width: "half" },
      ]}
      initial={{ from: `${addMonths(`${today.slice(0, 7)}-01`, -1)}`, to: today }}
      action="出力する"
      onSave={async ({ from, to }) => {
        // 読むだけなので、画面を読み直さない
        const { exportInvoiceBalances } = await act(EXPORT, { scope, from, to }, []);
        downloadCsvText(`未収と過入_${scope}_${from}_${to}.csv`, exportInvoiceBalances);
        onClose();
      }}
    />
  );
}

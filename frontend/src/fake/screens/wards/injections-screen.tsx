"use client";

import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Badge } from "@/components/ui/badge";
import { useFakeStore } from "@/fake/store";
import { summarizeOrder } from "@/fake/screens/orders/order-forms";
import { formatDate, formatTime } from "@/lib/format";
import { AdministrationPanel, TASK_STATUS_VARIANT } from "./administration-panel";
import { inpatientsOf } from "./stay";
import { withWard } from "./with-ward";

/** S15 注射の実施（UC-048、UC-049、UC-050） */
export const InjectionsScreen = withWard("injections", function Injections({ ward, layout }) {
  const { data } = useFakeStore();
  const [selectedId, setSelectedId] = useState<string>();

  const today = data.now.slice(0, 10);
  const patients = inpatientsOf(data, ward.id).map(({ patient }) => patient);
  const rows = data.tasks
    .filter((task) => task.scheduledAt.startsWith(today))
    .flatMap((task) => {
      const patient = patients.find((p) => p.id === task.patientId);
      const order = data.orders.find((o) => o.id === task.orderId);
      return patient && order ? [{ ...task, patient, order }] : [];
    })
    .sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt));
  const selected = rows.find((row) => row.id === selectedId);
  const remaining = rows.filter((row) => row.status === "未投与" || row.status === "予定日超過").length;

  return layout(
    <>
      <ScreenTitle title={`${formatDate(data.now)} の投与`} note={`残り ${remaining} 件`} />
      <DataTable
        rows={rows}
        title={(row) => row.patient.name}
        titleHeader="患者"
        detail={(row) => row.patient.patientNumber}
        selectedId={selected?.id}
        onSelect={setSelectedId}
        empty="今日の投与はありません。"
        columns={[
          { header: "予定", width: "w-18", cell: (row) => <strong>{formatTime(row.scheduledAt)}</strong> },
          {
            header: "薬",
            width: "w-2/5",
            wrap: true,
            cell: (row) => (
              <>
                <span className="font-medium">{summarizeOrder(row.order)}</span>
                <span className="ml-2 text-xs text-muted-foreground">
                  {row.order.kind === "注射" && row.order.values.technique}
                </span>
              </>
            ),
          },
          {
            header: "状態",
            width: "w-28",
            cell: (row) => <Badge variant={TASK_STATUS_VARIANT[row.status]}>{row.status}</Badge>,
          },
        ]}
      />
    </>,
    selected ? (
      <AdministrationPanel
        key={selected.id}
        task={selected}
        order={selected.order}
        patient={selected.patient}
        heading={
          <>
            <h2 className="text-lg font-bold">{selected.patient.name}</h2>
            <p className="text-xs text-muted-foreground">{selected.patient.patientNumber}</p>
          </>
        }
      />
    ) : (
      <EmptyPanel>一覧から投与を選ぶと、ここに操作が出ます。</EmptyPanel>
    ),
  );
});

"use client";

import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { scheduledTimeOf, TASK_STATUS_VARIANT } from "@/features/administration/administration";
import { AdministrationPanel } from "@/features/administration/administration-panel";
import { describeMedicines } from "@/features/orders/order-summary";
import { AlertBadges } from "@/features/patient/alert-badges";
import { graphql } from "@/gql";
import { execute } from "@/lib/api";
import { formatDate } from "@/lib/format";
import { useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { withWard } from "./with-ward";

const WARD_TASKS = graphql(`
  query WardTasks($wardId: Long!, $date: Date!) {
    scheduledTasks(wardId: $wardId, from: $date) {
      status
      isOverdue
      performerName
      roomName
      patient {
        id
        patientNumber
        name
      }
      alerts {
        ...PatientAlerts
      }
      task {
        ...TaskFields
      }
      rp {
        ...RpFields
      }
      record {
        ...AdministrationFields
      }
    }
  }
`);

const PATIENT_BY_WRISTBAND = graphql(`
  query PatientByWristband($code: String!) {
    patientByWristband(code: $code) {
      patient {
        id
        name
      }
    }
  }
`);

/** S15 注射の実施（UC-049、UC-050） */
export const InjectionsScreen = withWard("injections", function Injections({ ward, now, layout }) {
  const today = now.slice(0, 10);
  // ほかの職員の実施が映るようにする
  const query = useData(WARD_TASKS, { wardId: ward.id, date: today }, { pollSeconds: 30 });
  const { reasons, submit, clear } = useSubmit();
  const [selectedId, setSelectedId] = useState<string>();
  /** リストバンドを読み取った患者。その人の投与だけを出す */
  const [scanned, setScanned] = useState<{ id: number; name: string } | null>(null);
  const [code, setCode] = useState("");

  const rows = (query.data?.scheduledTasks ?? [])
    .flatMap(({ rp, ...item }) => (rp ? [{ ...item, rp, id: String(item.task.id) }] : []))
    .filter(({ patient }) => !scanned || patient.id === scanned.id)
    .sort((a, b) => (a.task.scheduledTime ?? "").localeCompare(b.task.scheduledTime ?? "") || a.task.id - b.task.id);
  const selected = rows.find((row) => row.id === selectedId);
  const remaining = rows.filter(({ status }) => status === "未投与" || status === "予定日超過").length;

  const scan = () =>
    submit(async () => {
      const { patientByWristband } = await execute(PATIENT_BY_WRISTBAND, { code: code.trim() });
      setScanned(patientByWristband.patient);
      setSelectedId(undefined);
      setCode("");
    });

  return layout(
    <>
      <ScreenTitle title={`${formatDate(today)} の投与`} note={query.data && `残り ${remaining} 件`}>
        {scanned ? (
          <Button variant="secondary" onClick={() => setScanned(null)}>
            {scanned.name} さんだけを表示中。全員に戻す
          </Button>
        ) : (
          <form
            onSubmit={(event) => {
              event.preventDefault();
              if (code.trim()) scan();
            }}
          >
            <Input
              aria-label="リストバンドを読み取って患者を選ぶ"
              placeholder="リストバンドを読み取る"
              autoComplete="off"
              className="w-56"
              value={code}
              onChange={(event) => {
                clear();
                setCode(event.target.value);
              }}
            />
          </form>
        )}
      </ScreenTitle>
      <div className="mb-3 empty:hidden">
        <Refusal reasons={reasons} />
      </div>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            number={(row) => row.patient.patientNumber}
            title={(row) => row.patient.name}
            titleHeader="患者"
            detail={(row) => (
              <>
                {row.roomName}
                <span className="ml-2 inline-flex flex-wrap gap-1 align-middle empty:hidden">
                  <AlertBadges patientId={row.patient.id} alerts={row.alerts} />
                </span>
              </>
            )}
            selectedId={selected?.id}
            onSelect={setSelectedId}
            empty="今日の投与はありません。"
            columns={[
              { header: "予定", width: "w-18", cell: (row) => <strong>{scheduledTimeOf(row.task)}</strong> },
              {
                header: "薬",
                width: "w-2/5",
                wrap: true,
                cell: ({ rp }) => (
                  <>
                    <span className="font-medium">{describeMedicines(rp)}</span>
                    <span className="ml-2 text-xs text-muted-foreground">{rp.rp.injectionTechnique}</span>
                  </>
                ),
              },
              {
                header: "状態",
                width: "w-28",
                cell: ({ status, isOverdue }) =>
                  status === "未投与" && isOverdue ? (
                    <Badge variant="problem">予定超過</Badge>
                  ) : (
                    <Badge variant={TASK_STATUS_VARIANT[status]}>{status}</Badge>
                  ),
              },
            ]}
          />
        )}
      </Loaded>
    </>,
    selected ? (
      <AdministrationPanel
        key={selected.id}
        dose={selected}
        rp={selected.rp}
        patient={selected.patient}
        heading={
          <>
            <h2 className="text-lg font-bold">{selected.patient.name}</h2>
            <p className="text-xs text-muted-foreground">
              {selected.roomName}　{selected.patient.patientNumber}　{scheduledTimeOf(selected.task)}
            </p>
          </>
        }
      />
    ) : (
      <EmptyPanel>一覧から投与を選ぶと、ここに操作が出ます。</EmptyPanel>
    ),
  );
});

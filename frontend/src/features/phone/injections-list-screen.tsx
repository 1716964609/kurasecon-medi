"use client";

import { ScanBarcodeIcon, XIcon } from "lucide-react";
import { useEffect, useState } from "react";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { scheduledTimeOf, TASK_STATUS_VARIANT } from "@/features/administration/administration";
import { describeMedicines } from "@/features/orders/order-summary";
import { findByWristband, isRemaining, useWardInjections } from "@/features/wards/ward-injections";
import { useSubmit } from "@/lib/use-submit";
import { BarcodeCamera } from "./barcode-camera";
import { PatientCard } from "./patient-card";
import { EmptyCard, PhonePage } from "./phone-page";
import { usePhoneWard, WardSelect } from "./phone-ward";
import { withNow } from "./with-now";

/** 病棟の、今日の注射。時刻の順に並べ、リストバンドを読むと、その人の分だけにする（UC-049） */
export const InjectionsListScreen = withNow(function InjectionsList({ today }) {
  const { ward } = usePhoneWard(today);
  const query = useWardInjections(ward?.id, today);
  const { isSending, reasons, submit, clear } = useSubmit();
  const [isScanning, setIsScanning] = useState(false);
  // 画面は裏に残ることがある。離れたら、カメラを閉じておく
  useEffect(() => () => setIsScanning(false), []);
  /** リストバンドを読み取った患者 */
  const [scanned, setScanned] = useState<{ id: number; name: string } | null>(null);
  const [showsAll, setShowsAll] = useState(false);

  const all = (query.data ?? []).filter(({ patient }) => !scanned || patient.id === scanned.id);
  const remaining = all.filter(isRemaining);
  const shown = showsAll ? all : remaining;
  const names = [`まだ ${query.data ? remaining.length : ""}`, `すべて ${query.data ? all.length : ""}`];

  const scan = (code: string) =>
    submit(async () => {
      setScanned(await findByWristband(code));
      setIsScanning(false);
    });

  return (
    <PhonePage
      title={<WardSelect today={today} />}
      footer={
        !isScanning && (
          <Button
            size="lg"
            className="flex-1"
            onClick={() => {
              clear();
              setIsScanning(true);
            }}
          >
            <ScanBarcodeIcon data-icon="inline-start" className="size-5" aria-hidden />
            リストバンドを読み取る
          </Button>
        )
      }
    >
      <h1 className="text-lg font-bold">今日の注射</h1>
      {isScanning && (
        <>
          <BarcodeCamera label="リストバンドを読み取る" paused={isSending} onRead={scan} />
          <Button variant="ghost" onClick={() => setIsScanning(false)}>
            読み取りをやめる
          </Button>
        </>
      )}
      <Refusal reasons={reasons} />
      {scanned && (
        <Button
          variant="secondary"
          className="h-11 justify-between"
          aria-label={`${scanned.name} さんだけを表示中。全員に戻す`}
          onClick={() => setScanned(null)}
        >
          {scanned.name} さんだけを表示中
          <XIcon aria-hidden />
        </Button>
      )}
      <Chips
        label="出す注射"
        options={names}
        value={names[showsAll ? 1 : 0]}
        onChange={(name) => setShowsAll(name === names[1])}
      />
      <Loaded query={query}>
        {() =>
          shown.length === 0 ? (
            <EmptyCard>
              {all.length === 0 ? "今日の注射はありません。" : "今日の注射は、すべて終わりました。"}
            </EmptyCard>
          ) : (
            shown.map(({ id, patient, alerts, roomName, task, rp, status, isOverdue }) => (
              <PatientCard
                key={id}
                href={`/m/injections/${id}`}
                patient={patient}
                alerts={alerts}
                detail={roomName}
                lead={<span className="w-14 flex-none text-xl font-bold">{scheduledTimeOf(task)}</span>}
              >
                <p className="w-full font-medium">{describeMedicines(rp)}</p>
                <span className="text-xs text-muted-foreground">{rp.rp.injectionTechnique}</span>
                {status === "未投与" ? (
                  isOverdue && <Badge variant="problem">予定超過</Badge>
                ) : (
                  <Badge variant={TASK_STATUS_VARIANT[status]}>{status}</Badge>
                )}
              </PatientCard>
            ))
          )
        }
      </Loaded>
    </PhonePage>
  );
});

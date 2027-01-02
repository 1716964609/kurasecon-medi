"use client";

import { ScanBarcodeIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { PatientSearch } from "@/features/patient/patient-search";
import { findByWristband } from "@/features/wards/ward-injections";
import { useWardStatus } from "@/features/wards/ward-status";
import { roleOf } from "@/guide";
import { phonePatientUrl, phoneTabs } from "@/lib/role-home";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { BarcodeCamera } from "./barcode-camera";
import { describeStay } from "./describe-stay";
import { PatientCard } from "./patient-card";
import { EmptyCard, PhonePage } from "./phone-page";
import { inpatientsOf } from "./phone-ward";
import { withNow } from "./with-now";

const SCOPES = ["担当", "すべて"] as const;

/** 入院中の患者。医師は、自分が担当する人から見る。探すか、リストバンドを読むと、そのほかの人も開ける */
export const PatientsListScreen = withNow(function PatientsList({ today }) {
  const router = useRouter();
  const staff = useMe()?.staff;
  const role = roleOf(staff?.occupation);
  const query = useWardStatus(today, null);
  const { isSending, reasons, submit, clear } = useSubmit();
  const [isScanning, setIsScanning] = useState(false);
  // 画面は裏に残ることがある。離れたら、カメラを閉じておく
  useEffect(() => () => setIsScanning(false), []);
  const [scope, setScope] = useState<(typeof SCOPES)[number]>("担当");

  const all = inpatientsOf(query.data);
  const shown = role === "医師" && scope === "担当" ? all.filter(({ doctor }) => doctor?.id === staff?.id) : all;
  const wards = [...new Map(shown.map(({ ward }) => [ward.id, ward])).values()];
  const open = (patientId: number) => router.push(phonePatientUrl(patientId));
  const home = phoneTabs(role)[0].href;

  return (
    <PhonePage title={<h1>患者</h1>} back={home === "/m/ward" ? home : undefined}>
      <div className="flex items-start gap-2 [&_input]:h-11">
        <div className="min-w-0 flex-1">
          <PatientSearch placeholder="氏名、番号、生年月日で探す" onSelect={({ patient }) => open(patient.id)} />
        </div>
        <Button
          size="icon"
          variant="secondary"
          aria-label="リストバンドを読み取る"
          aria-expanded={isScanning}
          className="size-11"
          onClick={() => {
            clear();
            setIsScanning(!isScanning);
          }}
        >
          <ScanBarcodeIcon className="size-5" aria-hidden />
        </Button>
      </div>
      {isScanning && (
        <BarcodeCamera
          label="リストバンドを読み取る"
          paused={isSending}
          onRead={(code) => submit(async () => open((await findByWristband(code)).id))}
        />
      )}
      <Refusal reasons={reasons} />
      {role === "医師" && <Chips label="出す患者" options={SCOPES} value={scope} onChange={setScope} />}
      <Loaded query={query}>
        {() =>
          shown.length === 0 ? (
            <EmptyCard>{all.length > 0 ? "担当する入院患者はいません。" : "入院中の患者はいません。"}</EmptyCard>
          ) : (
            wards.map((ward) => (
              <section key={ward.id} aria-label={ward.name} className="flex flex-col gap-3">
                <h2 className="mt-1 font-bold">{ward.name}</h2>
                {shown
                  .filter((stay) => stay.ward.id === ward.id)
                  .map((stay) => (
                    <PatientCard
                      key={stay.hospitalizationId}
                      href={phonePatientUrl(stay.patient.id)}
                      patient={stay.patient}
                      alerts={stay.alerts}
                      detail={describeStay(stay, today)}
                    >
                      <Badge variant="secondary">入院 {stay.dayNumber} 日目</Badge>
                      {stay.plannedDischargeOn === today && <Badge variant="info">今日 退院</Badge>}
                    </PatientCard>
                  ))}
              </section>
            ))
          )
        }
      </Loaded>
    </PhonePage>
  );
});

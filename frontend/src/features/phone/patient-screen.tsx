"use client";

import { MicIcon, PencilIcon } from "lucide-react";
import { use, useState } from "react";
import { usePatientBand, type PatientScreenProps } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Button } from "@/components/ui/button";
import { useEncounters } from "@/features/patient/encounters";
import { InpatientRecordDialog } from "@/features/records/inpatient-record-dialog";
import { RecordingDialog, type DraftKind } from "@/features/records/recording-dialog";
import { useWardStatus } from "@/features/wards/ward-status";
import { roleOf, type Role } from "@/guide";
import { useMe } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { useUrlFilters } from "@/lib/use-url-filters";
import { cn } from "@/lib/utils";
import { PatientLabs } from "./patient-labs";
import { PatientOrders } from "./patient-orders";
import { PatientOverview } from "./patient-overview";
import { PatientRecords } from "./patient-records";
import { PatientAlertRow, PatientTitle } from "./patient-title";
import { PatientVitals } from "./patient-vitals";
import { EmptyCard, PhonePage } from "./phone-page";
import { inpatientsOf, type Inpatient } from "./phone-ward";

const LIST = "/m/patients";

export type ChartPartProps = PatientScreenProps & {
  /** いま入院している病床。外来の患者では空 */
  stay: Inpatient | undefined;
  onOpen: (tab: ChartTab) => void;
};
export type ChartTab = keyof typeof PARTS;
const PARTS = {
  要点: PatientOverview,
  検温: PatientVitals,
  記録: PatientRecords,
  検査: PatientLabs,
  オーダー: PatientOrders,
};
const TABS = Object.keys(PARTS) as ChartTab[];

/** 入院の記録を書く職種と、録音から作る下書きの種類 */
const DRAFT_KINDS: Partial<Record<Role, DraftKind[]>> = {
  医師: ["診察SOAP", "IC"],
  看護師: ["看護記録"],
  療法士: ["リハビリ記録"],
};

/** 一人の患者を、歩きながら見て、話して書く画面 */
export function PatientScreen({ params }: { params: Promise<{ patientId: string }> }) {
  const { patientId } = use(params);
  const now = useNow();
  return now && <PatientLoader key={patientId} patientId={Number(patientId)} now={now} />;
}

function PatientLoader({ patientId, now }: { patientId: number; now: string }) {
  const query = usePatientBand(patientId, now.slice(0, 10));
  if (query.data) return <Chart data={query.data} now={now} />;
  return (
    <PhonePage title="患者" back={LIST}>
      {query.error?.code === "NOT_FOUND" || Number.isNaN(patientId) ? (
        <EmptyCard>この患者は見つかりません。</EmptyCard>
      ) : (
        <Loaded query={query}>{() => null}</Loaded>
      )}
    </PhonePage>
  );
}

function Chart({ data, now }: { data: NonNullable<ReturnType<typeof usePatientBand>["data"]>; now: string }) {
  const { patient, age, alerts, hasSameName } = data.patient;
  const today = now.slice(0, 10);
  const { params, setParam } = useUrlFilters();
  const tab = TABS.find((one) => one === params.get("tab")) ?? "要点";
  const Part = PARTS[tab];
  const stay = inpatientsOf(useWardStatus(today, null).data).find((one) => one.patient.id === patient.id);
  const hospitalizationId = useEncounters(patient.id, today)?.activeStay?.hospitalization.id;
  const role = roleOf(useMe()?.staff.occupation);
  const draftKinds = role && DRAFT_KINDS[role];
  const [dialog, setDialog] = useState<"録音" | "記録" | null>(null);

  return (
    <PhonePage
      back={LIST}
      title={
        <PatientTitle
          name={patient.name}
          detail={[
            patient.patientNumber,
            `${age ?? "年齢不明"} ${patient.sex}`,
            stay?.place,
            hasSameName && "同姓同名あり",
          ]
            .filter(Boolean)
            .join("　")}
        />
      }
      below={
        <>
          <PatientAlertRow patientId={patient.id} alerts={alerts} />
          <div role="group" aria-label="見るもの" className="flex gap-1 px-3 pb-2">
            {TABS.map((one) => (
              <button
                key={one}
                type="button"
                aria-pressed={one === tab}
                className={cn(
                  "h-10 flex-1 rounded-lg text-stone-foreground outline-none focus-visible:ring-2 focus-visible:ring-white",
                  one === tab && "bg-background font-bold text-foreground",
                )}
                onClick={() => setParam("tab", one === "要点" ? null : one)}
              >
                {one}
              </button>
            ))}
          </div>
        </>
      }
      footer={
        draftKinds &&
        hospitalizationId && (
          <>
            <Button size="lg" variant="secondary" className="px-5" onClick={() => setDialog("記録")}>
              <PencilIcon data-icon="inline-start" aria-hidden />
              書く
            </Button>
            <Button size="lg" className="flex-1" onClick={() => setDialog("録音")}>
              <MicIcon data-icon="inline-start" className="size-5" aria-hidden />
              話して記録する
            </Button>
          </>
        )
      }
    >
      <Part patient={patient} now={now} stay={stay} onOpen={(next) => setParam("tab", next)} />
      {dialog === "録音" && draftKinds && hospitalizationId && (
        <RecordingDialog
          patientId={patient.id}
          kinds={draftKinds}
          target={{ hospitalizationId }}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === "記録" && hospitalizationId && (
        <InpatientRecordDialog hospitalizationId={hospitalizationId} now={now} onClose={() => setDialog(null)} />
      )}
    </PhonePage>
  );
}

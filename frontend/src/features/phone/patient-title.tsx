import { AlertBadges } from "@/features/patient/alert-badges";
import type { PatientAlertsFragment } from "@/gql/graphql";

/** 上の帯に出す、いま開いている患者。取り違えないように、どの画面でも同じ場所に出す */
export function PatientTitle({ name, detail }: { name: string; detail?: string }) {
  return (
    <div className="py-2">
      <h1 className="truncate leading-tight">{name}</h1>
      {detail && <p className="truncate font-sans text-xs font-normal text-stone-foreground">{detail}</p>}
    </div>
  );
}

/** 氏名の下の、アレルギーと感染症。なければ何も出さない */
export function PatientAlertRow({ patientId, alerts }: { patientId: number; alerts: PatientAlertsFragment }) {
  return (
    <div className="flex flex-wrap gap-1.5 px-4 pb-2.5 empty:hidden">
      <AlertBadges patientId={patientId} alerts={alerts} />
    </div>
  );
}

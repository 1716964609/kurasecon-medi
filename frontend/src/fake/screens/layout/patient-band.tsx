import Link from "next/link";
import { SessionStatusBadge } from "@/components/session-status-badge";
import { Badge } from "@/components/ui/badge";
import { useFakeStore } from "@/fake/store";
import type { Patient, SessionStatus } from "@/fake/types";
import { accidentsOn } from "@/fake/screens/accidents/combination";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { METHOD_VARIANT } from "@/features/accidents/labels";
import { insuranceLabel } from "@/features/patient/insurance-label";
import { formatAge } from "@/lib/format";
import { cn } from "@/lib/utils";

/** 「外来」は S04、ほかは S06～S12。「交通事故」（S41）は、事故のある患者だけに出す */
const TABS = [
  { label: "外来" },
  { label: "記録", path: "records" },
  { label: "データ", path: "data" },
  { label: "疾患", path: "diseases" },
  { label: "オーダー", path: "orders" },
  { label: "会計", path: "billing" },
  { label: "交通事故", path: "accidents" },
  { label: "個人", path: "profile" },
  { label: "ファイル", path: "files" },
] as const;

export type PatientTab = (typeof TABS)[number]["label"];

/** 患者の帯。取り違えを防ぐため、氏名と番号をいつも同じ場所に大きく出す。 */
export function PatientBand({
  patient,
  today,
  status,
  currentTab,
}: {
  patient: Patient;
  today: string;
  status?: SessionStatus;
  currentTab: PatientTab;
}) {
  const { data } = useFakeStore();
  const hasSameName = data.patients.some(
    (p) => p.id !== patient.id && (p.name === patient.name || p.kana === patient.kana),
  );
  // 「外来」は、まだ受付のままの診察を開くと「診察中」になるので、始まった診察だけにつなぐ
  const latestSession = data.sessions
    .filter((s) => s.patientId === patient.id && s.status !== "受付")
    .sort((a, b) => b.scheduledAt.localeCompare(a.scheduledAt))[0];

  return (
    <header className="@container">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <h1 className="text-[1.75rem] leading-snug font-bold">{patient.name}</h1>
        {status && <SessionStatusBadge status={status} />}
        {hasSameName && <Badge variant="pending">同姓同名</Badge>}
        <CautionBadges patientId={patient.id} />
        <Badge variant="secondary">{insuranceLabel(patient.insurance)}</Badge>
        {accidentsOn(data, patient.id, today).map(({ accident, route }) => (
          <Badge key={accident.id} variant={METHOD_VARIANT[route.method]}>
            交通事故　{route.method}
          </Badge>
        ))}
      </div>
      <p className="mt-0.5">
        <span className="mr-3.5 font-bold">{patient.patientNumber}</span>
        {patient.kana}　{formatAge(patient.birthDate, today)}　{patient.sex}
      </p>
      <nav aria-label="患者のタブ" className="mt-2.5 flex gap-3 border-b whitespace-nowrap @xl:gap-6">
        {TABS.filter(
          ({ label }) =>
            label !== "交通事故" || currentTab === label || data.accidents.some((a) => a.patientId === patient.id),
        ).map((tab) => {
          const active = tab.label === currentTab;
          const href =
            "path" in tab ? `/patients/${patient.id}/${tab.path}` : latestSession && `/sessions/${latestSession.id}`;
          const className = cn(
            "border-b-3 border-transparent px-0.5 pt-1.5 pb-2 text-muted-foreground outline-none hover:text-foreground focus-visible:underline",
            active && "border-tab-line font-bold text-foreground",
          );
          return href ? (
            <Link key={tab.label} href={href} className={className} aria-current={active ? "page" : undefined}>
              {tab.label}
            </Link>
          ) : (
            <span key={tab.label} className={cn(className, "opacity-55")} title="外来の診察はまだありません">
              {tab.label}
            </span>
          );
        })}
      </nav>
    </header>
  );
}

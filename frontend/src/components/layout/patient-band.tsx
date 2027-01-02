import { SessionStatusBadge } from "@/components/session-status-badge";
import { Badge } from "@/components/ui/badge";
import { PatientLanguageBadges } from "@/features/languages/language-badges";
import { AlertBadges } from "@/features/patient/alert-badges";
import { insuranceLabel } from "@/features/patient/insurance-label";
import type { PatientBandQuery } from "@/gql/graphql";
import { BackToList } from "./back-to-list";
import { FolderTabs } from "./folder-tabs";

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
export function PatientBand({ data, currentTab }: { data: PatientBandQuery; currentTab: PatientTab }) {
  const { patient, age, hasSameName, alerts } = data.patient;
  const { current } = data.patientInsurances;
  const hasAccident = data.patientTrafficAccidents.length > 0;
  // 「外来」は、まだ受付のままの診察を開くと「診察中」になるので、始まった診察だけにつなぐ
  const session = data.sessions.findLast((s) => s.session.status !== "受付")?.session;

  return (
    <header className="@container flex-none">
      <FolderTabs
        closedReason="今日の外来の診察は、まだありません"
        tabs={TABS.filter(({ label }) => label !== "交通事故" || currentTab === label || hasAccident).map((tab) => ({
          label: tab.label,
          isCurrent: tab.label === currentTab,
          href: "path" in tab ? `/patients/${patient.id}/${tab.path}` : session && `/sessions/${session.id}`,
        }))}
      />
      <div className="paper relative z-1 rounded-t-sm px-7 pt-3 pb-3">
        <BackToList isVisit={currentTab === "外来"} />
        <div className="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-1.5">
          <h1 className="text-[1.75rem] leading-snug font-bold">{patient.name}</h1>
          {currentTab === "外来" && session && <SessionStatusBadge status={session.status} />}
          {hasSameName && <Badge variant="pending">同姓同名</Badge>}
          <AlertBadges patientId={patient.id} alerts={alerts} />
          <Badge variant="secondary">
            {current ? insuranceLabel({ ...current.insurance, burdenRate: current.burdenRate }) : "保険の登録なし"}
          </Badge>
          <PatientLanguageBadges patientId={patient.id} />
        </div>
        <p className="mt-0.5">
          <span className="mr-3.5 font-bold">{patient.patientNumber}</span>
          {patient.kana}　{age ?? "年齢不明"}　{patient.sex}
        </p>
      </div>
    </header>
  );
}

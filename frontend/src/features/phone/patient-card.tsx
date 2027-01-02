import Link from "next/link";
import { AlertBadges } from "@/features/patient/alert-badges";
import type { PatientAlertsFragment } from "@/gql/graphql";

/** 一人の患者。紙のどこを押しても開く。感染症の印だけは、別に押せる（BR-223） */
export function PatientCard({
  href,
  patient,
  alerts,
  detail,
  lead,
  children,
}: {
  href: string;
  patient: { id: number; name: string };
  alerts: PatientAlertsFragment;
  /** 病床、年齢、退院の予定など */
  detail: React.ReactNode;
  /** 氏名の左に大きく出すもの。例：投与の時刻 */
  lead?: React.ReactNode;
  /** 今日の仕事の印 */
  children?: React.ReactNode;
}) {
  return (
    <article className="paper relative flex gap-3 rounded-xl px-4 py-3 shadow-raised has-[a:active]:bg-accent">
      {lead}
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <h2 className="text-[1.0625rem] font-bold">
            <Link
              href={href}
              className="outline-none after:absolute after:inset-0 after:rounded-xl focus-visible:after:ring-2 focus-visible:after:ring-ring"
            >
              {patient.name}
            </Link>
          </h2>
          <span className="relative z-1 ml-auto flex flex-wrap justify-end gap-1 empty:hidden">
            <AlertBadges patientId={patient.id} alerts={alerts} />
          </span>
        </div>
        <p className="text-[0.8125rem] text-muted-foreground">{detail}</p>
        <div className="mt-0.5 flex flex-wrap items-center gap-1.5 empty:hidden">{children}</div>
      </div>
    </article>
  );
}

import { SessionStatusBadge } from "@/components/session-status-badge";
import { Badge } from "@/components/ui/badge";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { usePatientLanguages } from "@/features/languages/language";
import { LanguageBadges } from "@/features/languages/language-badges";
import { AlertBadges } from "@/features/patient/alert-badges";
import type { SessionRowFragment } from "@/gql/graphql";
import { formatAge, formatTime } from "@/lib/format";
import { qualificationState } from "./qualification-state";

export function ReceptionTable({
  rows,
  today,
  selectedId,
  onSelect,
}: {
  rows: SessionRowFragment[];
  today: string;
  selectedId?: number;
  onSelect: (sessionId: string) => void;
}) {
  const languages = usePatientLanguages(rows.map(({ patient }) => patient.id));
  if (rows.length === 0) {
    return (
      <p className="rounded-lg bg-muted px-4 py-10 text-center text-muted-foreground">この条件の受付はありません。</p>
    );
  }

  return (
    <Table>
      <TableHeader>
        <TableRow className="hover:bg-transparent">
          <TableHead className="w-16">受付</TableHead>
          <TableHead>患者</TableHead>
          <TableHead className="w-28">来院目的</TableHead>
          <TableHead className="w-32">担当医</TableHead>
          <TableHead className="w-28">保険資格</TableHead>
          <TableHead className="w-24">状態</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map(({ session, patient, alerts, visitPurpose, doctor, qualification }) => (
          <TableRow
            key={session.id}
            data-state={session.id === selectedId ? "selected" : undefined}
            data-picked={session.id === selectedId || undefined}
            className="cursor-pointer"
            onClick={() => onSelect(String(session.id))}
          >
            <TableCell>{formatTime(session.scheduledAt)}</TableCell>
            <TableCell className="whitespace-normal">
              <button
                type="button"
                aria-pressed={session.id === selectedId}
                className="mr-3 rounded-sm text-[0.9375rem] font-bold outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                {patient.name}
              </button>
              <span className="text-xs text-muted-foreground">
                {patient.kana}・{formatAge(patient.birthDate, session.scheduledAt)} {patient.sex}
              </span>
              <span className="ml-3 inline-flex gap-1 align-middle empty:hidden">
                <AlertBadges patientId={patient.id} alerts={alerts} />
                <LanguageBadges language={languages.get(patient.id)} />
              </span>
            </TableCell>
            <TableCell>{visitPurpose.name}</TableCell>
            <TableCell>{doctor.name}</TableCell>
            <TableCell>
              {session.scheduledAt.startsWith(today) ? (
                <QualificationLabel state={qualificationState(qualification, today)} />
              ) : (
                "―"
              )}
            </TableCell>
            <TableCell>
              <SessionStatusBadge status={session.status} />
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

/** ほとんどの行に出る「確認済」には色を付けない（ui-guidelines.md の 2.2） */
function QualificationLabel({ state }: { state: ReturnType<typeof qualificationState> }) {
  if (state === "確認済") return state;
  return <Badge variant={state === "変更あり" || state === "無効" ? "problem" : "pending"}>{state}</Badge>;
}

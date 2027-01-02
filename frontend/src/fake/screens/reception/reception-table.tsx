import { Badge } from "@/components/ui/badge";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { SessionStatusBadge } from "@/components/session-status-badge";
import type { Patient, Qualification, Session } from "@/fake/types";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { formatAge, formatTime } from "@/lib/format";

export function ReceptionTable({
  sessions,
  patientOf,
  today,
  selectedId,
  onSelect,
}: {
  sessions: Session[];
  patientOf: (session: Session) => Patient;
  today: string;
  selectedId?: string;
  onSelect: (sessionId: string) => void;
}) {
  if (sessions.length === 0) {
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
        {sessions.map((session) => {
          const patient = patientOf(session);
          return (
            <TableRow
              key={session.id}
              data-state={session.id === selectedId ? "selected" : undefined}
              data-picked={session.id === selectedId || undefined}
              className="cursor-pointer"
              onClick={() => onSelect(session.id)}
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
                  {patient.kana}・{formatAge(patient.birthDate, today)} {patient.sex}
                </span>
                <span className="ml-3 inline-flex gap-1 align-middle">
                  <CautionBadges patientId={patient.id} />
                </span>
              </TableCell>
              <TableCell>{session.visitPurpose}</TableCell>
              <TableCell>{session.doctor}</TableCell>
              <TableCell>
                <QualificationLabel qualification={session.qualification} />
              </TableCell>
              <TableCell>
                <SessionStatusBadge status={session.status} />
              </TableCell>
            </TableRow>
          );
        })}
      </TableBody>
    </Table>
  );
}

/** ほとんどの行に出る「一致」には色を付けない（ui-guidelines.md の 2.2） */
function QualificationLabel({ qualification: { state } }: { qualification: Qualification }) {
  if (state === "一致") return state;
  return <Badge variant={state === "変更あり" || state === "無効" ? "problem" : "pending"}>{state}</Badge>;
}

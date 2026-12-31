"use client";

import { useRouter } from "next/navigation";
import { DataTable } from "@/components/data-table";
import { Loaded } from "@/components/loaded";
import { MoreButton } from "@/components/more-button";
import { SessionStatusBadge } from "@/components/session-status-badge";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { graphql } from "@/gql";
import { formatDateTime, toLocal } from "@/lib/format";
import { usePages } from "@/lib/query";

const VISITS = graphql(`
  query PatientVisits($patientId: Long!, $after: SessionPositionInput) {
    patientSessions(patientId: $patientId, after: $after) {
      hasMore
      sessions {
        hasRecord
        session {
          id
          scheduledAt
          status
        }
        visitPurpose {
          name
        }
        doctor {
          name
        }
      }
    }
  }
`);

/** 患者の外来の受付。過去のものも、これからのものも、新しい順に並べる（UC-027 の A6） */
export function VisitsDialog({ patientId, onClose }: { patientId: number; onClose: () => void }) {
  const router = useRouter();
  const query = usePages(VISITS, { patientId }, ({ patientSessions: { sessions, hasMore } }) => {
    const last = sessions.at(-1)?.session;
    return hasMore && last ? { after: { id: last.id, scheduledAt: last.scheduledAt } } : undefined;
  });

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>外来の受付</DialogTitle>
          <DialogDescription>
            選ぶと、その日の診療録とオーダーを開きます。「受付」のものを医師が開くと、診察中になります。
          </DialogDescription>
        </DialogHeader>
        <div className="flex min-h-0 flex-col gap-3 overflow-y-auto">
          <Loaded query={query}>
            {(pages) => (
              <DataTable
                rows={pages
                  .flatMap(({ patientSessions }) => patientSessions.sessions)
                  .map((visit) => ({ ...visit, id: String(visit.session.id) }))}
                title={({ session }) => formatDateTime(toLocal(session.scheduledAt))}
                titleHeader="受付"
                onSelect={(id) => router.push(`/sessions/${id}`)}
                columns={[
                  { header: "来院目的", width: "w-32", cell: ({ visitPurpose }) => visitPurpose.name },
                  { header: "担当医", width: "w-32", cell: ({ doctor }) => doctor.name },
                  { header: "診療録", width: "w-20", cell: ({ hasRecord }) => (hasRecord ? "あり" : "―") },
                  {
                    header: "状態",
                    width: "w-26",
                    cell: ({ session }) => <SessionStatusBadge status={session.status} />,
                  },
                ]}
                empty="外来の受付はありません。"
              />
            )}
          </Loaded>
          <MoreButton query={query} />
        </div>
      </DialogContent>
    </Dialog>
  );
}

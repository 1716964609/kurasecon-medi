"use client";

import { useState } from "react";
import { Loaded } from "@/components/loaded";
import { MoreButton } from "@/components/more-button";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { usePatientOrders } from "@/features/orders/patient-orders";
import { InpatientRecordDialog, type InpatientRecord } from "@/features/records/inpatient-record-dialog";
import { usePatientRecords } from "@/features/records/patient-records";
import { parseRecord } from "@/features/records/record-content";
import { RecordImages } from "@/features/records/record-images";
import { useRehabilitations } from "@/features/records/rehabilitation-dialog";
import { formatDateTime, toLocal } from "@/lib/format";
import { useStaffName } from "@/lib/use-me";
import { cn } from "@/lib/utils";
import { EmptyCard } from "./phone-page";
import type { ChartPartProps } from "./patient-screen";

/** これより長い本文は、初めは途中まで出す */
const LONG_TEXT = 160;

type Entry = {
  key: string;
  title: string;
  at: string;
  by: string;
  content: string;
  isUnapproved?: boolean;
  /** 直せる入院の記録 */
  view?: InpatientRecord;
};

/** どの職種の記録も、新しい順に並べる（UC-028 の手順 2） */
export function PatientRecords({ patient, now }: ChartPartProps) {
  const { encounters, stay, inpatient, outpatient, outpatientRecords } = usePatientRecords(
    patient.id,
    now.slice(0, 10),
  );
  const staffName = useStaffName();
  const orders = usePatientOrders(patient.id, "リハビリ").data;
  const rehabilitations = useRehabilitations(orders && [...orders.active, ...orders.ended]);
  const [editing, setEditing] = useState<InpatientRecord | null>(null);

  const entries: Entry[] = [
    ...(inpatient.data ?? [])
      .flatMap(({ inpatientRecords }) => inpatientRecords)
      .filter(({ record }) => record.status !== "削除済")
      .map((view) => ({
        key: `record-${view.record.id}`,
        title: `${view.type.name}の記録`,
        at: view.record.performedAt,
        by: view.author.name,
        content: view.record.content,
        isUnapproved: view.record.status === "未承認",
        view,
      })),
    ...outpatientRecords.map((record) => ({
      key: `record-${record.id}`,
      title: "外来診療録",
      at: record.performedAt,
      by: staffName(record.authorId),
      content: record.content,
      isUnapproved: record.status === "未承認",
    })),
    ...rehabilitations
      .flatMap(({ records }) => records)
      .filter(({ record }) => !record.isDeleted)
      .map(({ record, therapistName }) => ({
        key: `rehabilitation-${record.id}`,
        title: "リハビリの実施",
        at: record.startedAt,
        by: therapistName,
        content: record.content,
      })),
  ].sort((a, b) => b.at.localeCompare(a.at));

  return (
    <Loaded query={{ ...inpatient, data: encounters && inpatient.data }}>
      {() => (
        <>
          {entries.length === 0 && <EmptyCard>記録はまだありません。</EmptyCard>}
          {entries.map(({ key, ...entry }) => (
            <RecordCard key={key} {...entry} patientId={patient.id} onEdit={setEditing} />
          ))}
          <MoreButton query={outpatient}>もっと前の外来診療録を見る</MoreButton>
          {editing && stay && (
            <InpatientRecordDialog
              hospitalizationId={stay.hospitalization.id}
              view={editing}
              now={now}
              onClose={() => setEditing(null)}
            />
          )}
        </>
      )}
    </Loaded>
  );
}

function RecordCard({
  title,
  at,
  by,
  content,
  isUnapproved,
  view,
  patientId,
  onEdit,
}: Omit<Entry, "key"> & { patientId: number; onEdit: (view: InpatientRecord) => void }) {
  const { text, fileIds } = parseRecord(content);
  const isLong = text.length > LONG_TEXT;
  const [isOpen, setIsOpen] = useState(false);
  return (
    <article className="paper flex flex-col gap-1.5 rounded-xl px-4 py-3 shadow-raised">
      <header className="flex flex-wrap items-center gap-x-2">
        <h2 className="text-base font-bold">{title}</h2>
        {isUnapproved && <Badge variant="pending">未承認</Badge>}
        {view && (
          <Button variant="ghost" size="sm" className="ml-auto -mr-3 px-3 text-info" onClick={() => onEdit(view)}>
            直す
          </Button>
        )}
        <p className="w-full text-xs text-muted-foreground">
          {formatDateTime(toLocal(at))}　{by}
        </p>
      </header>
      <p className={cn("leading-relaxed whitespace-pre-wrap", isLong && !isOpen && "line-clamp-5")}>{text}</p>
      <RecordImages patientId={patientId} fileIds={fileIds} />
      {isLong && (
        <Button variant="secondary" size="sm" className="self-start" onClick={() => setIsOpen(!isOpen)}>
          {isOpen ? "短くする" : "続きを見る"}
        </Button>
      )}
    </article>
  );
}

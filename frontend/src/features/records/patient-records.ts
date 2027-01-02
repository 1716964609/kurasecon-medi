import { useEncounters } from "@/features/patient/encounters";
import { graphql } from "@/gql";
import { addDays, toOffset } from "@/lib/format";
import { useDataList, usePages } from "@/lib/query";

const INPATIENT_RECORDS = graphql(`
  query InpatientRecords($hospitalizationId: Long!) {
    inpatientRecords(hospitalizationId: $hospitalizationId, includesDeleted: true) {
      aiConfirmedBy
      author {
        name
      }
      type {
        id
        name
      }
      record {
        ...RecordDocument
        format
        hospitalizationId
      }
    }
  }
`);

const OUTPATIENT_RECORDS = graphql(`
  query OutpatientRecords($sessionId: Long!, $before: DateTime!, $isFirst: Boolean!) {
    outpatientRecord(sessionId: $sessionId) @include(if: $isFirst) {
      record {
        ...RecordDocument
      }
    }
    pastOutpatientRecords(sessionId: $sessionId, before: $before) {
      ...RecordDocument
    }
  }
`);
/** pastOutpatientRecords が一度に返す件数。これより少なければ、続きはない */
const PAST_RECORDS = 20;

/** 患者の、入院の記録と外来診療録。パソコンとスマートフォンで同じものを読む */
export function usePatientRecords(patientId: number, today: string) {
  const encounters = useEncounters(patientId, today);
  const stays = encounters?.stays ?? [];
  const inpatient = useDataList(
    INPATIENT_RECORDS,
    stays.map(({ hospitalization }) => ({ hospitalizationId: hospitalization.id })),
    { enabled: !!encounters },
  );
  // 新しい受付の診療録と、それより前のもの。どれか一つの受付から、その患者の外来診療録を順に読める
  const sessionId = encounters?.latestSessionId;
  const outpatient = usePages(
    OUTPATIENT_RECORDS,
    { sessionId: sessionId ?? 0, before: toOffset(`${addDays(today, 1)}T00:00`), isFirst: true },
    ({ pastOutpatientRecords: past }) =>
      past.length === PAST_RECORDS ? { before: past[past.length - 1].performedAt, isFirst: false } : undefined,
    { enabled: sessionId !== undefined },
  );

  // 書く先は、いまの入院。退院した後も、サマリーなどを直前の入院に書ける
  const stay = encounters?.activeStay ?? stays.toSorted((a, b) => b.hospitalization.id - a.hospitalization.id)[0];
  const outpatientRecords = (outpatient.data ?? [])
    .flatMap((page) => [page.outpatientRecord?.record, ...page.pastOutpatientRecords])
    .filter((record) => !!record);
  return { encounters, stays, stay, sessionId, inpatient, outpatient, outpatientRecords };
}

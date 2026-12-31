import { graphql } from "@/gql";
import type { ScoreTableRevisionsQuery } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";

const REVISIONS = graphql(`
  query ScoreTableRevisions {
    scoreTableRevisions {
      id
      name
      effectiveFrom
      status
      confirmedAt
    }
  }
`);

export type Revision = ScoreTableRevisionsQuery["scoreTableRevisions"][number];

/** 点数表の版。新しい順 */
export function useRevisions() {
  const query = useData(REVISIONS, {});
  return {
    query,
    revisions: (query.data?.scoreTableRevisions ?? []).toSorted((a, b) =>
      b.effectiveFrom.localeCompare(a.effectiveFrom),
    ),
    labelOf: ({ name, effectiveFrom }: Revision) => `${name}（${formatShortDate(effectiveFrom)}）`,
  };
}

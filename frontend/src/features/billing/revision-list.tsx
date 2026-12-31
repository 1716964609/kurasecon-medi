import type { RevisionFieldsFragment } from "@/gql/graphql";
import { formatDateTime, toLocal } from "@/lib/format";
import { formatNumber } from "@/lib/money";

/** 会計の変更の履歴。新しい順に届く（BR-158、BR-188） */
export function RevisionList({ revisions }: { revisions: RevisionFieldsFragment[] }) {
  if (revisions.length === 0) return <p className="text-muted-foreground">変更はまだありません。</p>;
  return (
    <ul className="divide-y border-b">
      {revisions.map(({ staffName, revision: { id, editedAt, trigger, pointDifference } }) => (
        <li key={id} className="flex gap-3 py-2">
          <span className="text-muted-foreground">{formatDateTime(toLocal(editedAt))}</span>
          <span>{trigger}</span>
          <span className="text-muted-foreground">{staffName ?? "自動"}</span>
          <span className="ml-auto">
            {pointDifference > 0 && "+"}
            {formatNumber(pointDifference)}点
          </span>
        </li>
      ))}
    </ul>
  );
}

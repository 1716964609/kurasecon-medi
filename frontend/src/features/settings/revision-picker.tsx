"use client";

import { Loaded } from "@/components/loaded";
import { Chips } from "@/components/chips";
import { useUrlFilters } from "@/lib/use-url-filters";
import { useRevisions, type Revision } from "./revisions";

/** 点数表の版を選んでから、その版の内容を出す。選んだ版は URL に残し、タブを替えても同じ版を見せる */
export function RevisionPicker({
  children,
}: {
  children: (revision: Revision, others: { value: string; label: string }[]) => React.ReactNode;
}) {
  const { query, revisions, labelOf } = useRevisions();
  const { params, setParam } = useUrlFilters();
  const revision = revisions.find(({ id }) => String(id) === params.get("revision")) ?? revisions.at(0);
  return (
    <Loaded query={query}>
      {() =>
        revision ? (
          <>
            <div className="mb-4">
              <Chips
                label="版"
                options={revisions.map(labelOf)}
                value={labelOf(revision)}
                onChange={(label) =>
                  setParam("revision", String(revisions.find((r) => labelOf(r) === label)?.id ?? ""))
                }
              />
            </div>
            {children(
              revision,
              revisions.filter((r) => r !== revision).map((r) => ({ value: String(r.id), label: labelOf(r) })),
            )}
          </>
        ) : (
          <p className="text-muted-foreground">
            版がありません。先に「国のマスター」で、国のファイルを取り込んでください。
          </p>
        )
      }
    </Loaded>
  );
}

/** 確定した版は変えられない（UC-005） */
export const readOnlyReason = ({ status }: Revision) =>
  status === "確定"
    ? "確定した版は変えられません。変えるときは「国のマスター」で新しい版を取り込み、前の版から複製してください。"
    : undefined;

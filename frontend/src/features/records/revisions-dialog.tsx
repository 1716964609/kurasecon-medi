"use client";

import { useState } from "react";
import { Loaded } from "@/components/loaded";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { graphql } from "@/gql";
import type { DocumentRevisionsQuery } from "@/gql/graphql";
import { formatDateTime, formatTime, toLocal } from "@/lib/format";
import { useData } from "@/lib/query";
import { diffText } from "@/lib/text-diff";
import { parseRecord } from "./record-content";

const REVISIONS = graphql(`
  query DocumentRevisions($documentId: Long!) {
    documentRevisions(clinicalDocumentId: $documentId) {
      editedBy {
        name
      }
      revision {
        id
        content
        editedAt
      }
    }
  }
`);

type Revision = DocumentRevisionsQuery["documentRevisions"][number];

/** 同じ人が続けて保存した版を、一つにまとめる間隔 */
const GROUP_MINUTES = 5;

/** 新しい順。まとまりの中も新しい順 */
function groupsOf(revisions: Revision[]): Revision[][] {
  const groups: Revision[][] = [];
  for (const row of revisions.toSorted((a, b) => b.revision.id - a.revision.id)) {
    const later = groups.at(-1)?.at(-1);
    const isContinued =
      later !== undefined &&
      later.editedBy.name === row.editedBy.name &&
      Date.parse(later.revision.editedAt) - Date.parse(row.revision.editedAt) <= GROUP_MINUTES * 60_000;
    if (isContinued) groups.at(-1)!.push(row);
    else groups.push([row]);
  }
  return groups;
}

/** 記録の変更履歴（BR-058）。版はすべて残っていて、画面では、続けて直した分をまとめて見せる */
export function RevisionsDialog({ documentId, onClose }: { documentId: number; onClose: () => void }) {
  const query = useData(REVISIONS, { documentId });
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>変更履歴</DialogTitle>
          <DialogDescription>
            新しい順です。前の内容から<Added>足したところ</Added>と<Removed>消したところ</Removed>に、印を付けています。
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ documentRevisions }) => {
            const groups = groupsOf(documentRevisions);
            return (
              <ol className="min-h-0 divide-y overflow-y-auto">
                {groups.map((group, index) => (
                  <RevisionGroup key={group[0].revision.id} group={group} previous={groups.at(index + 1)?.[0]} />
                ))}
              </ol>
            );
          }}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}

function RevisionGroup({ group, previous }: { group: Revision[]; previous?: Revision }) {
  const [isOpen, setIsOpen] = useState(false);
  const [latest] = group;
  const oldest = group.at(-1)!;
  const from = formatDateTime(toLocal(oldest.revision.editedAt));
  const to = formatTime(toLocal(latest.revision.editedAt));
  return (
    <li className="flex flex-col gap-1.5 py-3">
      <p className="flex min-h-7 items-center gap-2 text-xs text-muted-foreground">
        {from.endsWith(to) ? from : `${from}～${to}`}　{latest.editedBy.name}
        {group.length > 1 && (
          <Button variant="ghost" size="xs" className="text-info" onClick={() => setIsOpen(!isOpen)}>
            {isOpen ? "まとめて見る" : `${group.length} 回の保存を分けて見る`}
          </Button>
        )}
      </p>
      {isOpen ? (
        group.map((row, index) => (
          <div key={row.revision.id} className="flex flex-col gap-1">
            <p className="text-xs text-muted-foreground">{formatTime(toLocal(row.revision.editedAt))}</p>
            <Changes row={row} previous={group.at(index + 1) ?? previous} />
          </div>
        ))
      ) : (
        <Changes row={latest} previous={previous} />
      )}
    </li>
  );
}

function Changes({ row, previous }: { row: Revision; previous?: Revision }) {
  const { text, fileIds } = parseRecord(row.revision.content);
  const before = previous && parseRecord(previous.revision.content);
  const images = fileIds.length - (before?.fileIds.length ?? 0);
  return (
    <>
      <p className="rounded-lg bg-paper px-3.5 py-2.5 whitespace-pre-wrap">
        {before
          ? diffText(before.text, text).map(({ kind, text: part }, index) =>
              kind === "足した" ? (
                <Added key={index}>{part}</Added>
              ) : kind === "消した" ? (
                <Removed key={index}>{part}</Removed>
              ) : (
                part
              ),
            )
          : text}
      </p>
      {fileIds.length > 0 && (
        <p className="text-xs text-muted-foreground">
          画像 {fileIds.length} 枚{before && images !== 0 && `（${images > 0 ? "+" : "−"}${Math.abs(images)}）`}
        </p>
      )}
    </>
  );
}

const Added = ({ children }: { children: React.ReactNode }) => (
  <ins className="rounded-sm bg-done-soft text-done no-underline">{children}</ins>
);
const Removed = ({ children }: { children: React.ReactNode }) => (
  <del className="rounded-sm bg-problem-soft text-problem">{children}</del>
);

"use client";

import { Loaded } from "@/components/loaded";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { graphql } from "@/gql";
import { formatDateTime, toLocal } from "@/lib/format";
import { useData } from "@/lib/query";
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

/** 記録の変更履歴（BR-058） */
export function RevisionsDialog({ documentId, onClose }: { documentId: number; onClose: () => void }) {
  const query = useData(REVISIONS, { documentId });
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>変更履歴</DialogTitle>
          <DialogDescription>保存するたびに、そのときの内容が残ります。新しい順です。</DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ documentRevisions }) => (
            <ol className="min-h-0 divide-y overflow-y-auto">
              {documentRevisions
                .toSorted((a, b) => b.revision.id - a.revision.id)
                .map(({ editedBy, revision }) => {
                  const { text, fileIds } = parseRecord(revision.content);
                  return (
                    <li key={revision.id} className="flex flex-col gap-1.5 py-3">
                      <p className="text-xs text-muted-foreground">
                        {formatDateTime(toLocal(revision.editedAt))}　{editedBy.name}
                        {fileIds.length > 0 && `　画像 ${fileIds.length} 枚`}
                      </p>
                      <p className="rounded-lg bg-paper px-3.5 py-2.5 whitespace-pre-wrap">{text}</p>
                    </li>
                  );
                })}
            </ol>
          )}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}

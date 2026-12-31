"use client";

import { UploadIcon } from "lucide-react";
import { useRef } from "react";
import { DataTable, type Column } from "@/components/data-table";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { uploadFile, type ApiError } from "@/lib/api";
import { useSubmit } from "@/lib/use-submit";

type Offer = { id: number; fileName: string };

/**
 * 審査支払機関から届いたファイルを取り込む。返戻と通知で共通に使う。
 * オンライン請求システムに置いてあるものを選ぶか、手元のファイルを送る
 */
export function OnlineFilesDialog<Row extends Offer>({
  title,
  description,
  query,
  offers,
  columns,
  accept,
  onDownload,
  onImport,
  onClose,
}: {
  title: string;
  description: string;
  query: { data: unknown; error: ApiError | null; refetch: () => unknown };
  offers: Row[];
  columns: Column<Row & { id: string }>[];
  accept: string;
  /** オンライン請求システムから受け取り、置いた場所を返す */
  onDownload: (id: number) => Promise<string>;
  onImport: (storageKey: string) => Promise<unknown>;
  onClose: () => void;
}) {
  const input = useRef<HTMLInputElement>(null);
  const { isSending, reasons, submit } = useSubmit();

  const take = (getKey: () => Promise<string>) =>
    submit(async () => {
      await onImport(await getKey());
      onClose();
    });
  // 拡張子だけのファイルなので、種類は文字のファイルとして送る
  const send = async (file: File) => (await uploadFile(new File([file], file.name, { type: "text/plain" }))).key;

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        <div className="min-h-0 overflow-y-auto">
          <Loaded query={query}>
            {() => (
              <DataTable
                rows={offers.map((offer) => ({ ...offer, id: String(offer.id) }))}
                title={({ fileName }) => fileName}
                titleHeader="オンライン請求システムのファイル"
                columns={[
                  ...columns,
                  {
                    header: "操作",
                    width: "w-24",
                    cell: ({ id }) => (
                      <Button
                        variant="secondary"
                        size="xs"
                        disabled={isSending}
                        onClick={() => take(() => onDownload(Number(id)))}
                      >
                        取り込む
                      </Button>
                    ),
                  },
                ]}
                empty="新しく届いたファイルはありません。"
              />
            )}
          </Loaded>
        </div>
        <Refusal reasons={reasons} />
        <DialogFooter>
          <Button variant="secondary" className="mr-auto" disabled={isSending} onClick={() => input.current?.click()}>
            <UploadIcon data-icon="inline-start" aria-hidden />
            手元のファイルを入れる
          </Button>
          <input
            ref={input}
            type="file"
            hidden
            accept={accept}
            aria-label="ファイルを選ぶ"
            onChange={(event) => {
              const [file] = event.target.files ?? [];
              if (file) take(() => send(file));
              event.target.value = "";
            }}
          />
          <Button onClick={onClose}>閉じる</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

"use client";

import { useEffect, useEffectEvent, useRef } from "react";
import { createPortal } from "react-dom";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { documentNumber } from "@/lib/document-number";
import { cn } from "@/lib/utils";

/** D18 印刷のプレビュー。重ねた表示は紙に出ないので、同じ中身を印刷用に body の直下にも置く（globals.css の @media print） */
export function PrintDialog({
  open,
  onOpenChange,
  title,
  fileName,
  children,
  pages = [children],
  isLandscape = false,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  /** PDF に保存するときの名前。種類、患者番号、日付の順。氏名は入れない。中身を見分ける番号は、印刷するときに付ける */
  fileName: (string | null | undefined)[];
  children?: React.ReactNode;
  /** 2 枚以上を続けて印刷するとき */
  pages?: React.ReactNode[];
  /** 横向きの紙に印刷する */
  isLandscape?: boolean;
}) {
  const printButton = useRef<HTMLButtonElement>(null);
  const printed = useRef<HTMLDivElement>(null);

  // ブラウザは、画面の題を PDF の名前にする。同じ書類は同じ名前、違う書類は違う名前になるように、印刷の間だけ変える
  const pageTitle = useRef("");
  const rename = useEffectEvent(() => {
    const sheet = printed.current!;
    const own = pages.length === 1 ? sheet.querySelector<HTMLElement>("[data-document-number]") : null;
    const number = own?.dataset.documentNumber ?? documentNumber(sheet.textContent);
    pageTitle.current = document.title;
    document.title = [...fileName, number]
      .filter(Boolean)
      .join("_")
      .replace(/[\s/\\:*?"<>|-]+/g, "");
  });
  useEffect(() => {
    if (!open) return;
    const before = () => rename();
    const after = () => {
      document.title = pageTitle.current;
    };
    window.addEventListener("beforeprint", before);
    window.addEventListener("afterprint", after);
    return () => {
      window.removeEventListener("beforeprint", before);
      window.removeEventListener("afterprint", after);
    };
  }, [open]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        initialFocus={printButton}
        className={cn("flex max-h-[calc(100dvh-3rem)] flex-col", isLandscape ? "sm:max-w-6xl" : "sm:max-w-3xl")}
      >
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
        </DialogHeader>
        <div className="flex min-h-0 flex-col items-center gap-6 overflow-y-auto rounded-lg bg-muted p-6">
          {pages.map((page, index) => (
            <div
              key={index}
              className={cn(
                "flex min-h-150 w-full flex-none flex-col gap-5 bg-white p-10 text-black shadow-sm",
                !isLandscape && "max-w-150",
              )}
            >
              {page}
            </div>
          ))}
        </div>
        <DialogFooter>
          <DialogClose render={<Button variant="secondary" />}>閉じる</DialogClose>
          <Button ref={printButton} onClick={() => window.print()}>
            印刷
          </Button>
        </DialogFooter>
      </DialogContent>
      {open &&
        createPortal(
          <div ref={printed} data-print aria-hidden>
            {isLandscape && <style>{"@page { size: A4 landscape; }"}</style>}
            {pages.map((page, index) => (
              <div key={index} className="flex flex-col gap-5 not-last:break-after-page">
                {page}
              </div>
            ))}
          </div>,
          document.body,
        )}
    </Dialog>
  );
}

/** 帳票の中の、項目と値の表 */
export function PrintRows({ rows }: { rows: [label: string, value: React.ReactNode][] }) {
  return (
    <table className="w-full border-collapse text-sm">
      <tbody>
        {rows.map(([label, value]) => (
          <tr key={label}>
            <th scope="row" className="w-2/5 border border-neutral-400 px-3 py-1.5 text-left font-normal">
              {label}
            </th>
            <td className="border border-neutral-400 px-3 py-1.5 text-right">{value}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

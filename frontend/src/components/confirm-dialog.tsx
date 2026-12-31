"use client";

import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { useSubmit } from "@/lib/use-submit";

type Props = {
  title: string;
  description: React.ReactNode;
  action: string;
  /** 待つものを返すと、終わってから閉じる。断られたら、理由を出して開いたままにする */
  onConfirm: () => unknown;
};

/** 元に戻せない操作の前に確かめる。 */
export function ConfirmDialog({
  open,
  onOpenChange,
  ...props
}: Props & { open: boolean; onOpenChange: (open: boolean) => void }) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent showCloseButton={false}>
        <ConfirmBody {...props} onDone={() => onOpenChange(false)} />
      </DialogContent>
    </Dialog>
  );
}

function ConfirmBody({ title, description, action, onConfirm, onDone }: Props & { onDone: () => void }) {
  const { isSending, error, submit } = useSubmit();
  return (
    <>
      <DialogHeader>
        <DialogTitle>{title}</DialogTitle>
        <DialogDescription>{description}</DialogDescription>
      </DialogHeader>
      {error && <Notice tone="problem">{error}</Notice>}
      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button
          disabled={isSending}
          onClick={() =>
            submit(async () => {
              await onConfirm();
              onDone();
            })
          }
        >
          {action}
        </Button>
      </DialogFooter>
    </>
  );
}

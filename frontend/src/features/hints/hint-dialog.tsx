"use client";

import { ActionGroup } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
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
import { formatPeriod, formatShortDate } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import {
  ANSWER_HINT,
  ANSWERS,
  HINT_TONES,
  REASSIGN_HINT,
  RESPONSIBLE_ROLES,
  type HintView,
  type ResponsibleRole,
} from "./hint";

/** D37 手がかり。足りないもの、根拠、見送りの答え（UC-090、UC-091） */
export function HintDialog({
  view,
  canReassign,
  onClose,
}: {
  view: HintView;
  /** 入院の手がかりは、ほかの職種に渡せる（UC-091 の A2） */
  canReassign?: boolean;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const { hint, itemName, canAnswer } = view;
  const send = (action: () => Promise<unknown>) =>
    submit(async () => {
      await action();
      onClose();
    });
  const reassign = (responsibleRole: ResponsibleRole) =>
    send(() => act(REASSIGN_HINT, { id: hint.id, responsibleRole }));

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{itemName ?? hint.kind}</DialogTitle>
          <DialogDescription>
            {hint.kind}　
            {hint.lastServiceDate
              ? formatPeriod(hint.serviceDate, hint.lastServiceDate)
              : `${formatShortDate(hint.serviceDate)} の診療`}
          </DialogDescription>
        </DialogHeader>
        <Notice tone={HINT_TONES[hint.severity]}>{hint.message}</Notice>
        <p className="text-xs leading-relaxed text-muted-foreground">
          根拠　{hint.source}
          <br />
          実際に行ったことだけを、診療録、オーダー、傷病名に直してください。直して保存すると、ここから消えます。
        </p>
        <Refusal reasons={reasons} />
        {canAnswer ? (
          <section aria-label="直さないとき" className="flex flex-col gap-2">
            <h3 className="font-bold">直さないとき</h3>
            <div className="rounded-lg bg-panel p-1.5">
              <ActionGroup>
                {ANSWERS.map(({ answer, meaning }) => (
                  <button
                    key={answer}
                    type="button"
                    disabled={isSending}
                    className="flex w-full flex-col px-3.5 py-2 text-left outline-none hover:bg-secondary focus-visible:bg-secondary disabled:opacity-60"
                    onClick={() => send(() => act(ANSWER_HINT, { id: hint.id, answer }))}
                  >
                    <span className="font-medium">{answer}</span>
                    <span className="text-xs text-muted-foreground">{meaning}</span>
                  </button>
                ))}
              </ActionGroup>
            </div>
          </section>
        ) : (
          <Notice tone="info">
            答えを選べるのは、{hint.responsibleRole}だけです。内容を伝えるか、記録を代わりに入力してください。
          </Notice>
        )}
        {canReassign && (
          <div className="flex flex-wrap items-center gap-2 text-[0.8125rem]">
            自分の職種では答えられないとき
            {RESPONSIBLE_ROLES.filter((role) => role !== hint.responsibleRole).map((role) => (
              <Button key={role} variant="secondary" size="sm" disabled={isSending} onClick={() => reassign(role)}>
                {role}に渡す
              </Button>
            ))}
          </div>
        )}
        <DialogFooter>
          <DialogClose render={<Button variant="secondary" />}>閉じて直す</DialogClose>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

"use client";

import { useId, useState } from "react";
import { Field } from "@/components/form";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { DialogFooter } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { SampleNotice } from "@/features/ai/ai-notice";
import { graphql } from "@/gql";
import type { ConfirmDraftInput, DraftFieldsFragment } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

graphql(`
  fragment DraftFields on AiDraftView {
    notice
    madeBy
    draft {
      id
      kind
      draft
      transcript
    }
    vitals {
      name
      value
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateAiDraft($id: Long!, $draft: String!, $vitals: [HeardVitalInput!]) {
    updateAiDraft(id: $id, draft: $draft, vitals: $vitals) {
      notice
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmAiDraft($id: Long!, $input: ConfirmDraftInput!) {
    confirmAiDraft(id: $id, input: $input) {
      confirmedBy
    }
  }
`);

const DISCARD = graphql(`
  mutation DiscardAiDraft($id: Long!) {
    discardAiDraft(id: $id) {
      notice
    }
  }
`);

/** 下書きを直し、確かめてから、正式な記録にする */
export function DraftForm({
  view: { notice, madeBy, draft, vitals: heard },
  target,
  beforeConfirm,
  onClose,
}: {
  view: DraftFieldsFragment;
  target: ConfirmDraftInput;
  beforeConfirm?: () => Promise<unknown>;
  onClose: () => void;
}) {
  const id = useId();
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [content, setContent] = useState(draft.draft);
  const [vitals, setVitals] = useState(heard);
  const [isChecked, setIsChecked] = useState(false);

  async function confirm() {
    await beforeConfirm?.();
    await act(UPDATE, { id: draft.id, draft: content, vitals: vitals.filter(({ value }) => value) }, []);
    await act(CONFIRM, { id: draft.id, input: target });
    onClose();
  }

  return (
    <>
      {madeBy === "本物" ? (
        <Notice tone="pending">{notice}</Notice>
      ) : draft.transcript === null ? (
        <Notice tone="pending">AI は使わず、期間の中の記録を日付の順に並べました。直してから保存してください。</Notice>
      ) : (
        <SampleNotice madeBy={madeBy} title="見本の文章です">
          話した内容とは、関係がありません。
        </SampleNotice>
      )}
      <Field id={`${id}-content`} label={draft.kind}>
        <Textarea
          id={`${id}-content`}
          className="min-h-36 bg-paper leading-relaxed"
          value={content}
          onChange={(event) => setContent(event.target.value)}
        />
      </Field>
      {vitals.length > 0 && (
        <fieldset className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <legend className="mb-2 font-medium">聞き取ったバイタル（空にすると保存しない）</legend>
          {vitals.map(({ name, value }) => (
            <label key={name} className="flex items-center gap-1.5">
              {name}
              <Input
                className="w-20 text-right"
                value={value}
                onChange={(event) =>
                  setVitals(vitals.map((v) => (v.name === name ? { ...v, value: event.target.value } : v)))
                }
              />
            </label>
          ))}
        </fieldset>
      )}
      <label className="flex items-center gap-2 font-bold">
        <input
          type="checkbox"
          className="size-4.5 accent-primary"
          checked={isChecked}
          onChange={(event) => setIsChecked(event.target.checked)}
        />
        内容を確かめた
      </label>
      <Refusal reasons={reasons} />
      <DialogFooter>
        <Button
          variant="secondary"
          disabled={isSending}
          onClick={() =>
            submit(async () => {
              await act(DISCARD, { id: draft.id }, []);
              onClose();
            })
          }
        >
          破棄する
        </Button>
        <Button disabled={!isChecked || !content.trim() || isSending} onClick={() => submit(confirm)}>
          記録に保存
        </Button>
      </DialogFooter>
    </>
  );
}

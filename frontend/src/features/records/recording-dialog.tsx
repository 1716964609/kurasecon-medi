"use client";

import { MicIcon, SquareIcon } from "lucide-react";
import { useEffect, useId, useRef, useState } from "react";
import { Field, OptionSelect } from "@/components/form";
import { Notice } from "@/components/notice";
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
import { AI_REMAINING, AiNotice, useAiRemaining } from "@/features/ai/ai-notice";
import { graphql } from "@/gql";
import type { ConfirmDraftInput, DraftFieldsFragment } from "@/gql/graphql";
import { uploadFile } from "@/lib/api";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { DraftForm } from "./draft-form";

const DRAFT = graphql(`
  mutation DraftFromRecording($patientId: Long!, $kind: AiDraftKind!, $keys: [String!]!) {
    draftFromRecording(patientId: $patientId, kind: $kind, recordingKeys: $keys) {
      ...DraftFields
    }
  }
`);

export type DraftKind = DraftFieldsFragment["draft"]["kind"];

/** 区切りごとに送ると、途中で切れても、届いた分から下書きを作れる（UC-032 の A1） */
const CHUNK_MILLISECONDS = 10_000;
/** AI の費用を抑えるために、ここで止める */
const MAX_SECONDS = 60;
/** 声を聞き取れる範囲で、送る量を減らす */
const AUDIO_BITS_PER_SECOND = 64_000;

/** D11 録音と下書き（UC-032）。人が確かめるまで、正式な記録にしない（BR-073） */
export function RecordingDialog({
  patientId,
  kinds,
  target,
  beforeConfirm,
  onClose,
}: {
  patientId: number;
  kinds: DraftKind[];
  /** 確かめた下書きを入れる先 */
  target: ConfirmDraftInput;
  beforeConfirm?: () => Promise<unknown>;
  onClose: () => void;
}) {
  const [draft, setDraft] = useState<DraftFieldsFragment | null>(null);
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>録音して下書き</DialogTitle>
          <DialogDescription>録音と患者のデータは、AI の学習に使いません。</DialogDescription>
        </DialogHeader>
        {draft ? (
          <DraftForm view={draft} target={target} beforeConfirm={beforeConfirm} onClose={onClose} />
        ) : (
          <RecordingBody patientId={patientId} kinds={kinds} onDraft={setDraft} />
        )}
      </DialogContent>
    </Dialog>
  );
}

function RecordingBody({
  patientId,
  kinds,
  onDraft,
}: {
  patientId: number;
  kinds: DraftKind[];
  onDraft: (draft: DraftFieldsFragment) => void;
}) {
  const id = useId();
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const recorder = useRef<MediaRecorder | null>(null);
  const uploads = useRef<Promise<string>[]>([]);
  const [isRecording, setIsRecording] = useState(false);
  const [seconds, setSeconds] = useState(0);
  const [kind, setKind] = useState<DraftKind>(kinds[0]);
  const [isBlocked, setIsBlocked] = useState(false);
  const remaining = useAiRemaining("音声から記録");

  useEffect(() => {
    if (!isRecording) return;
    const timer = setInterval(() => setSeconds((s) => s + 1), 1000);
    const limit = setTimeout(stop, MAX_SECONDS * 1000);
    return () => {
      clearInterval(timer);
      clearTimeout(limit);
    };
  }, [isRecording]);

  // 途中で閉じたときも、マイクを使い続けない
  useEffect(() => () => stopMicrophone(recorder.current), []);

  async function start() {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true }).catch(() => null);
    setIsBlocked(!stream);
    if (!stream) return;
    uploads.current = [];
    recorder.current = new MediaRecorder(stream, { audioBitsPerSecond: AUDIO_BITS_PER_SECOND });
    recorder.current.ondataavailable = ({ data }) => {
      if (data.size === 0) return;
      const file = new File([data], "recording", { type: data.type.split(";")[0] });
      uploads.current.push(uploadFile(file).then(({ key }) => key));
    };
    recorder.current.start(CHUNK_MILLISECONDS);
    setSeconds(0);
    setIsRecording(true);
  }

  async function stop() {
    const current = recorder.current!;
    // 最後の区切りが届いてから止まる
    await new Promise((resolve) => {
      current.addEventListener("stop", resolve, { once: true });
      stopMicrophone(current);
    });
    setIsRecording(false);
  }

  async function makeDraft() {
    const sent = await Promise.allSettled(uploads.current);
    const keys = sent.flatMap((result) => (result.status === "fulfilled" ? result.value : []));
    onDraft((await act(DRAFT, { patientId, kind, keys }, [AI_REMAINING])).draftFromRecording);
  }

  const hasRecording = seconds > 0 && !isRecording;
  return (
    <>
      <AiNotice
        remaining={remaining}
        title="架空の内容だけを話してください"
        sends="声は、文字にするために"
        sample="話した内容の代わりに、見本の文章"
      />
      <div className="flex flex-col items-center gap-4 py-4">
        <p className="text-3xl font-bold tabular-nums">
          <span role="timer">{clock(seconds)}</span>
          <span className="text-base font-normal text-muted-foreground"> / {clock(MAX_SECONDS)}</span>
        </p>
        <Button
          size="lg"
          variant={isRecording ? "secondary" : "default"}
          disabled={remaining === undefined || isSending}
          onClick={isRecording ? stop : start}
        >
          {isRecording ? <SquareIcon aria-hidden /> : <MicIcon aria-hidden />}
          {isRecording ? "録音を止める" : hasRecording ? "録り直す" : "録音を始める"}
        </Button>
      </div>
      {isBlocked && (
        <Notice tone="problem">マイクを使えません。ブラウザの設定で、このサイトのマイクを許してください。</Notice>
      )}
      <Field id={`${id}-kind`} label="記録の種類">
        <OptionSelect
          id={`${id}-kind`}
          value={kind}
          options={kinds}
          onChange={(value) => setKind(value as DraftKind)}
        />
      </Field>
      <Refusal reasons={reasons} />
      <DialogFooter>
        <Button disabled={!hasRecording || isSending} onClick={() => submit(makeDraft)}>
          {isSending ? "作っています" : "下書きを作る"}
        </Button>
      </DialogFooter>
    </>
  );
}

const clock = (seconds: number) =>
  `${String(Math.floor(seconds / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`;

function stopMicrophone(recorder: MediaRecorder | null) {
  if (!recorder || recorder.state === "inactive") return;
  recorder.stop();
  recorder.stream.getTracks().forEach((track) => track.stop());
}

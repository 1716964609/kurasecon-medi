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
const CHUNK_MILLISECONDS = 60_000;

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

  useEffect(() => {
    if (!isRecording) return;
    const timer = setInterval(() => setSeconds((s) => s + 1), 1000);
    return () => clearInterval(timer);
  }, [isRecording]);

  // 途中で閉じたときも、マイクを使い続けない
  useEffect(() => () => stopMicrophone(recorder.current), []);

  async function start() {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true }).catch(() => null);
    setIsBlocked(!stream);
    if (!stream) return;
    uploads.current = [];
    recorder.current = new MediaRecorder(stream);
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
    onDraft((await act(DRAFT, { patientId, kind, keys }, [])).draftFromRecording);
  }

  const hasRecording = seconds > 0 && !isRecording;
  return (
    <>
      <div className="flex flex-col items-center gap-4 py-4">
        <p role="timer" className="text-3xl font-bold tabular-nums">
          {String(Math.floor(seconds / 60)).padStart(2, "0")}:{String(seconds % 60).padStart(2, "0")}
        </p>
        <Button size="lg" variant={isRecording ? "secondary" : "default"} onClick={isRecording ? stop : start}>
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

function stopMicrophone(recorder: MediaRecorder | null) {
  if (!recorder || recorder.state === "inactive") return;
  recorder.stop();
  recorder.stream.getTracks().forEach((track) => track.stop());
}

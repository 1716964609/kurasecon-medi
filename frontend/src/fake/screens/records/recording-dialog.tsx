"use client";

import { MicIcon, SquareIcon } from "lucide-react";
import { useEffect, useId, useState } from "react";
import { Field, OptionSelect } from "@/components/form";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Textarea } from "@/components/ui/textarea";

export const DRAFT_KINDS = ["診察SOAP", "看護記録", "リハビリ記録", "IC"] as const;
export type DraftKind = (typeof DRAFT_KINDS)[number];

// 見本の下書き。本物は、録音を文字に起こしてから AI が作る
const SAMPLE_DRAFTS: Record<DraftKind, string> = {
  診察SOAP:
    "S：昨日から咳が出る。夜は眠れている。\nO：体温 37.2℃、SpO2 97%。\nA：症状は軽い。\nP：3 日分の薬を出し、続くときは再診とする。",
  看護記録: "食事は 8 割。痛みの訴えなし。体の向きを自分で変えられる。",
  リハビリ記録: "平行棒の中を 2 往復歩いた。ふらつきはなかった。",
  IC: "病状と今後の治療を、本人と家族に説明した。質問はなく、同意を得た。",
};
const SAMPLE_VITALS = { temperature: "37.2", spo2: "97" };

/** D11 録音と下書き（UC-032）。人が確かめるまで、正式な記録にしない（BR-073） */
export function RecordingDialog({
  open,
  kinds = DRAFT_KINDS,
  onOpenChange,
  onSave,
}: {
  open: boolean;
  kinds?: readonly DraftKind[];
  onOpenChange: (open: boolean) => void;
  onSave: (draft: { kind: DraftKind; content: string; vitals?: Record<string, string> }) => void;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>録音して下書き</DialogTitle>
          <DialogDescription>
            録音と患者のデータは、AI の学習に使いません。見本なので、マイクは使いません。
          </DialogDescription>
        </DialogHeader>
        <RecordingBody kinds={kinds} onSave={onSave} onClose={() => onOpenChange(false)} />
      </DialogContent>
    </Dialog>
  );
}

function RecordingBody({
  kinds,
  onSave,
  onClose,
}: {
  kinds: readonly DraftKind[];
  onSave: (draft: { kind: DraftKind; content: string; vitals?: Record<string, string> }) => void;
  onClose: () => void;
}) {
  const id = useId();
  const [step, setStep] = useState<"録音前" | "録音中" | "種類" | "下書き">("録音前");
  const [seconds, setSeconds] = useState(0);
  const [kind, setKind] = useState<DraftKind>(kinds[0]);
  const [content, setContent] = useState("");
  const [usesVitals, setUsesVitals] = useState(true);
  const [isChecked, setIsChecked] = useState(false);

  useEffect(() => {
    if (step !== "録音中") return;
    const timer = setInterval(() => setSeconds((s) => s + 1), 1000);
    return () => clearInterval(timer);
  }, [step]);

  if (step === "録音前" || step === "録音中") {
    const isRecording = step === "録音中";
    return (
      <div className="flex flex-col items-center gap-4 py-6">
        <p role="timer" className="text-3xl font-bold tabular-nums">
          {String(Math.floor(seconds / 60)).padStart(2, "0")}:{String(seconds % 60).padStart(2, "0")}
        </p>
        <Button size="lg" onClick={() => setStep(isRecording ? "種類" : "録音中")}>
          {isRecording ? <SquareIcon aria-hidden /> : <MicIcon aria-hidden />}
          {isRecording ? "録音を終える" : "録音を始める"}
        </Button>
      </div>
    );
  }
  if (step === "種類") {
    return (
      <>
        <Field id={`${id}-kind`} label="記録の種類">
          <OptionSelect
            id={`${id}-kind`}
            value={kind}
            options={kinds}
            onChange={(value) => value && setKind(value as DraftKind)}
          />
        </Field>
        <DialogFooter>
          <Button variant="secondary" onClick={onClose}>
            破棄する
          </Button>
          <Button
            onClick={() => {
              setContent(SAMPLE_DRAFTS[kind]);
              setStep("下書き");
            }}
          >
            下書きを作る
          </Button>
        </DialogFooter>
      </>
    );
  }
  return (
    <>
      <Notice tone="pending">これは下書きです。内容を確かめて、違うところを直してください。</Notice>
      <Field id={`${id}-content`} label={kind}>
        <Textarea
          id={`${id}-content`}
          className="min-h-36 bg-paper leading-relaxed"
          value={content}
          onChange={(event) => setContent(event.target.value)}
        />
      </Field>
      {kind === "診察SOAP" && (
        <label className="flex items-center gap-2">
          <input
            type="checkbox"
            className="size-4.5 accent-primary"
            checked={usesVitals}
            onChange={(event) => setUsesVitals(event.target.checked)}
          />
          聞き取ったバイタルも保存する：体温 {SAMPLE_VITALS.temperature}℃、SpO2 {SAMPLE_VITALS.spo2}%
        </label>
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
      <DialogFooter>
        <Button variant="secondary" onClick={onClose}>
          破棄する
        </Button>
        <Button
          disabled={!isChecked || !content.trim()}
          onClick={() =>
            onSave({ kind, content, vitals: kind === "診察SOAP" && usesVitals ? SAMPLE_VITALS : undefined })
          }
        >
          記録に保存
        </Button>
      </DialogFooter>
    </>
  );
}

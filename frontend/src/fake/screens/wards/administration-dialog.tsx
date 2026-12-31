"use client";

import { CheckIcon } from "lucide-react";
import { useId, useState } from "react";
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
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { AdministrationTask, Order, Patient } from "@/fake/types";
import { orderDetails, summarizeOrder } from "@/fake/screens/orders/order-forms";
import { AllergyNote } from "@/fake/screens/patient/cautions";
import { formatTime } from "@/lib/format";
import { checkLabel, labelCode } from "./label";

/** 実施者の認証が効く長さ（BR-124） */
const AUTHENTICATION_MS = 5 * 60_000;

export type AdministrationResult = { by: string; isVerified: boolean; performedAt: string; note?: string };

type Props = {
  task: AdministrationTask;
  order: Order;
  patient: Patient;
  onClose: () => void;
  onDone: (result: AdministrationResult) => void;
};

/** 三点認証（UC-049）。実施者、患者、薬の順に確かめる */
export function AdministrationDialog(props: Props) {
  const { task, order, patient, onClose } = props;
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>注射の実施</DialogTitle>
          <DialogDescription>
            <span className="mr-3 font-bold text-foreground">{patient.name}</span>
            {formatTime(task.scheduledAt)}　{summarizeOrder(order)}　{orderDetails(order).join("　")}
          </DialogDescription>
        </DialogHeader>
        <AllergyNote patientId={patient.id} kind="薬剤" />
        <Steps {...props} />
      </DialogContent>
    </Dialog>
  );
}

function Steps({ order, patient, onClose, onDone }: Props) {
  const { data } = useFakeStore();
  const id = useId();
  const nurses = data.staffMembers.filter((s) => s.jobType === "看護師" || s.jobType === "医師").map((s) => s.name);
  const [by, setBy] = useState(nurses.includes(data.currentStaff) ? data.currentStaff : "例示 ゆき");
  const [password, setPassword] = useState("");
  const [authenticatedAt, setAuthenticatedAt] = useState<number | null>(null);
  const [isPatientMatched, setIsPatientMatched] = useState(false);
  const [isLabelMatched, setIsLabelMatched] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [isManual, setIsManual] = useState(false);
  const [manual, setManual] = useState({ patientNumber: "", label: "", reason: "" });
  // 実施した時刻は変えられる（BR-128）
  const [performedAt, setPerformedAt] = useState(data.now);
  const [comment, setComment] = useState("");

  const step = authenticatedAt === null ? 1 : !isPatientMatched ? 2 : !isLabelMatched ? 3 : 4;

  /** 認証から 5 分が過ぎていたら、実施者の確認からやり直す（UC-049 の A2） */
  function whileAuthenticated(action: () => void) {
    if (authenticatedAt !== null && Date.now() - authenticatedAt > AUTHENTICATION_MS) {
      setAuthenticatedAt(null);
      setPassword("");
      setError("認証から 5 分が過ぎました。もう一度パスワードを入れてください。");
      return;
    }
    setError(null);
    action();
  }

  function scanPatient(value: string) {
    whileAuthenticated(() => {
      if (value === patient.patientNumber) setIsPatientMatched(true);
      else setError("患者が違います。投薬を止めて、原因を確かめてください。");
    });
  }

  function scanLabel(value: string) {
    whileAuthenticated(() => {
      const result = checkLabel(order, value);
      if (result === "一致") setIsLabelMatched(true);
      else if (result === "期限切れ")
        setError("このラベルは期限切れです。オーダーが変わったので、新しいラベルを受け取ってください。");
      else setError("薬が違います。投薬を止めて、原因を確かめてください。");
    });
  }

  function record(isVerified: boolean) {
    if (!performedAt || performedAt > data.now) return setError("実施日時は、今より前にしてください。");
    const note = [!isVerified && `手入力：${manual.reason}`, comment.trim()].filter(Boolean).join("　");
    onDone({ by, isVerified, performedAt, note: note || undefined });
  }

  function recordManually() {
    whileAuthenticated(() => {
      if (manual.patientNumber !== patient.patientNumber) setError("患者番号が違います。");
      else if (checkLabel(order, manual.label) !== "一致") setError("Rp 番号が違います。");
      else if (!manual.reason.trim()) setError("バーコードを使わない理由を入れてください。");
      else record(false);
    });
  }

  return (
    <>
      <div className="flex min-h-0 flex-col gap-3 overflow-y-auto">
        <Step number={1} title="実施者" done={step > 1 ? by : undefined}>
          <form
            className="flex items-end gap-2"
            onSubmit={(event) => {
              event.preventDefault();
              if (!password) return setError("パスワードを入れてください。");
              setError(null);
              setAuthenticatedAt(Date.now());
            }}
          >
            <Field id={`${id}-by`} label="氏名" className="w-40">
              <OptionSelect id={`${id}-by`} value={by} options={nurses} onChange={(value) => value && setBy(value)} />
            </Field>
            <Field id={`${id}-password`} label="自分のパスワード" className="flex-1">
              <Input
                id={`${id}-password`}
                type="password"
                autoComplete="off"
                placeholder="見本では、何を入れても通ります"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
              />
            </Field>
            <Button type="submit">確認</Button>
          </form>
        </Step>
        {step >= 2 && !isManual && (
          <>
            <Step number={2} title="患者" done={step > 2 ? `${patient.name}　${patient.patientNumber}` : undefined}>
              <ScanInput label="リストバンドを読み取る" sample={patient.patientNumber} onScan={scanPatient} />
            </Step>
            {step >= 3 && (
              <Step number={3} title="薬" done={step > 3 ? labelCode(order) : undefined}>
                <ScanInput label="注射ラベルを読み取る" sample={labelCode(order)} onScan={scanLabel} />
              </Step>
            )}
          </>
        )}
        {step >= 2 && isManual && (
          <div className="flex flex-col gap-3 rounded-lg bg-muted px-4 py-3">
            <Notice tone="pending">バーコードで確かめていない実施として残ります。</Notice>
            <div className="grid grid-cols-2 gap-3">
              <Field id={`${id}-number`} label="患者番号">
                <Input
                  id={`${id}-number`}
                  className="bg-background"
                  value={manual.patientNumber}
                  onChange={(event) => setManual({ ...manual, patientNumber: event.target.value })}
                />
              </Field>
              <Field id={`${id}-label`} label="Rp 番号">
                <Input
                  id={`${id}-label`}
                  className="bg-background"
                  value={manual.label}
                  onChange={(event) => setManual({ ...manual, label: event.target.value })}
                />
              </Field>
            </div>
            <Field id={`${id}-reason`} label="理由">
              <Input
                id={`${id}-reason`}
                className="bg-background"
                value={manual.reason}
                onChange={(event) => setManual({ ...manual, reason: event.target.value })}
              />
            </Field>
          </div>
        )}
        {error && <Notice tone="problem">{error}</Notice>}
        {step === 4 && (
          <Notice tone="done" title="すべて一致しました">
            薬剤、患者、日付がオーダーと合っています。投薬してから、記録してください。
          </Notice>
        )}
        {(step === 4 || (step >= 2 && isManual)) && (
          <div className="grid grid-cols-[13rem_1fr] gap-3">
            <Field id={`${id}-at`} label="実施日時">
              <Input
                id={`${id}-at`}
                type="datetime-local"
                value={performedAt}
                onChange={(event) => setPerformedAt(event.target.value)}
              />
            </Field>
            <Field id={`${id}-comment`} label="実施のコメント">
              <Input id={`${id}-comment`} value={comment} onChange={(event) => setComment(event.target.value)} />
            </Field>
          </div>
        )}
      </div>
      <DialogFooter>
        {step >= 2 && step < 4 && (
          <Button variant="ghost" className="mr-auto" onClick={() => setIsManual(!isManual)}>
            {isManual ? "バーコードで確かめる" : "バーコードを使えない"}
          </Button>
        )}
        <Button variant="secondary" onClick={onClose}>
          やめる
        </Button>
        <Button
          disabled={isManual ? step < 2 : step < 4}
          onClick={isManual ? recordManually : () => whileAuthenticated(() => record(true))}
        >
          実施を記録
        </Button>
      </DialogFooter>
    </>
  );
}

function Step({
  number,
  title,
  done,
  children,
}: {
  number: number;
  title: string;
  done?: string;
  children: React.ReactNode;
}) {
  if (done) {
    return (
      <p className="flex items-center gap-2.5 rounded-lg bg-done-soft px-4 py-2.5 text-done">
        <CheckIcon className="size-4.5" aria-hidden />
        <strong>{title}</strong>
        {done}
      </p>
    );
  }
  return (
    <section
      aria-label={title}
      className="flex flex-col gap-2 rounded-lg bg-muted px-4 py-3 [&_[data-slot=input]]:bg-background [&_[data-slot=select-trigger]]:bg-background"
    >
      <h3 className="font-bold">
        {number}　{title}
      </h3>
      {children}
    </section>
  );
}

/** バーコードリーダーは、番号と Enter を打ち込む。見本では、ボタンで正しい番号を入れられる */
function ScanInput({ label, sample, onScan }: { label: string; sample: string; onScan: (value: string) => void }) {
  const [value, setValue] = useState("");
  return (
    <form
      className="flex gap-2"
      onSubmit={(event) => {
        event.preventDefault();
        onScan(value.trim());
        setValue("");
      }}
    >
      <Input
        aria-label={label}
        autoFocus
        autoComplete="off"
        placeholder={label}
        value={value}
        onChange={(event) => setValue(event.target.value)}
      />
      <Button type="button" variant="secondary" onClick={() => onScan(sample)}>
        見本を読み取る
      </Button>
    </form>
  );
}

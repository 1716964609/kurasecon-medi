"use client";

import { CheckIcon } from "lucide-react";
import { useId, useState } from "react";
import { Field } from "@/components/form";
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
import { Input } from "@/components/ui/input";
import { AllergyNote } from "@/features/orders/allergy-note";
import { describeMedicines, describeRp } from "@/features/orders/order-summary";
import type { RpView } from "@/features/orders/order-view";
import { graphql } from "@/gql";
import { execute } from "@/lib/api";
import { formatDate, toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { scheduledTimeOf, type Dose } from "./administration";
import { readInsteadOfReader } from "./barcode-reader";

const PERFORMER = graphql(`
  query PerformerVerification {
    home {
      staff {
        performerVerifiedAt
      }
    }
  }
`);

const VERIFY_PERFORMER = graphql(`
  mutation VerifyPerformer($password: String!) {
    verifyPerformer(password: $password)
  }
`);

const VERIFY = graphql(`
  query VerifyAdministration($taskId: Long!, $wristbandCode: String!, $labelCode: String) {
    verifyAdministration(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {
      status
    }
  }
`);

const ADMINISTER = graphql(`
  mutation Administer($taskId: Long!, $wristbandCode: String!, $labelCode: String!) {
    administer(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {
      status
    }
  }
`);

const ADMINISTER_MANUALLY = graphql(`
  mutation AdministerManually($taskId: Long!, $input: ManualAdministrationInput!) {
    administerManually(taskId: $taskId, input: $input) {
      status
    }
  }
`);

/** 実施者の認証が効く長さ（BR-124） */
const VERIFIED_MS = 5 * 60_000;

export type AdministeredPatient = { id: number; name: string; patientNumber: string };

type Props = { task: Dose["task"]; rp: RpView; patient: AdministeredPatient; onClose: () => void };

/** 三点認証（UC-049）。実施者、患者、薬の順に確かめる */
export function AdministrationDialog(props: Props) {
  const { task, rp, patient, onClose } = props;
  const { data } = useData(PERFORMER, {});
  const now = useNow();
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>注射の実施</DialogTitle>
          <DialogDescription>
            <span className="mr-3 font-bold text-foreground">{patient.name}</span>
            {formatDate(task.scheduledDate)} {scheduledTimeOf(task)}　{describeMedicines(rp)}　{describeRp(rp)}
          </DialogDescription>
        </DialogHeader>
        <AllergyNote patientId={patient.id} kind="注射" />
        {data && now && <Steps {...props} now={now} verifiedAt={data.home.staff.performerVerifiedAt} />}
      </DialogContent>
    </Dialog>
  );
}

function Steps({ task, patient, onClose, now, verifiedAt }: Props & { now: string; verifiedAt: string | null }) {
  const act = useAction();
  const { isSending, reasons, submit, clear } = useSubmit();
  const performer = useMe()?.staff.name ?? "";
  const id = useId();
  const [verifiedUntil, setVerifiedUntil] = useState(verifiedAt ? Date.parse(verifiedAt) + VERIFIED_MS : 0);
  const [password, setPassword] = useState("");
  const [wristbandCode, setWristbandCode] = useState<string | null>(null);
  const [labelCode, setLabelCode] = useState<string | null>(null);
  const [isManual, setIsManual] = useState(false);
  const [manual, setManual] = useState({ patientNumber: "", rpNumber: "", reason: "", performedAt: now });

  // 5 分が過ぎたら、実施者の確認からやり直す（A2）。確かめた患者と薬はそのまま残す
  const isPerformerVerified = Date.parse(toOffset(now)) < verifiedUntil;
  const step = !isPerformerVerified ? 1 : !wristbandCode ? 2 : !labelCode ? 3 : 4;

  const verifyPerformer = () =>
    submit(async () => {
      const answer = await execute(VERIFY_PERFORMER, { password });
      setVerifiedUntil(Date.parse(answer.verifyPerformer));
      setPassword("");
    });

  const scanWristband = (read: () => string | Promise<string>) =>
    submit(async () => {
      const code = await read();
      await execute(VERIFY, { taskId: task.id, wristbandCode: code, labelCode: null });
      setWristbandCode(code);
    });

  const scanLabel = (read: () => string | Promise<string>) =>
    submit(async () => {
      const code = await read();
      await execute(VERIFY, { taskId: task.id, wristbandCode: wristbandCode!, labelCode: code });
      setLabelCode(code);
    });

  const record = () =>
    submit(async () => {
      if (isManual) {
        const { patientNumber, rpNumber, reason, performedAt } = manual;
        await act(ADMINISTER_MANUALLY, {
          taskId: task.id,
          input: {
            patientNumber: patientNumber.trim(),
            rpNumber: Number(rpNumber),
            reason: reason.trim(),
            performedAt: toOffset(performedAt || now),
          },
        });
      } else {
        await act(ADMINISTER, { taskId: task.id, wristbandCode: wristbandCode!, labelCode: labelCode! });
      }
      onClose();
    });

  const manualField = (name: keyof typeof manual, label: string, type = "text") => (
    <Field id={`${id}-${name}`} label={label}>
      <Input
        id={`${id}-${name}`}
        type={type}
        className="bg-background"
        value={manual[name]}
        onChange={(event) => setManual({ ...manual, [name]: event.target.value })}
      />
    </Field>
  );

  return (
    <>
      <div className="flex min-h-0 flex-col gap-3 overflow-y-auto">
        <Step number={1} title="実施者" done={step > 1 ? performer : undefined}>
          <form
            className="flex items-end gap-2"
            onSubmit={(event) => {
              event.preventDefault();
              if (password) verifyPerformer();
            }}
          >
            <Field id={`${id}-password`} label={`${performer} さんのパスワード`} className="flex-1">
              <Input
                id={`${id}-password`}
                type="password"
                // ブラウザが代わりに入れると、本人を確かめられない
                autoComplete="one-time-code"
                autoFocus
                value={password}
                onChange={(event) => setPassword(event.target.value)}
              />
            </Field>
            <Button type="submit" disabled={isSending || !password}>
              確認
            </Button>
          </form>
        </Step>
        {step >= 2 && !isManual && (
          <>
            <Step number={2} title="患者" done={step > 2 ? `${patient.name}　${patient.patientNumber}` : undefined}>
              <ScanInput
                label="リストバンドを読み取る"
                disabled={isSending}
                onScan={(code) => scanWristband(() => code)}
                onReadSample={() => scanWristband(() => readInsteadOfReader("リストバンド", patient.id, task))}
              />
            </Step>
            {step >= 3 && (
              <Step number={3} title="薬" done={step > 3 ? "注射ラベルがオーダーと合っています" : undefined}>
                <ScanInput
                  label="注射ラベルを読み取る"
                  disabled={isSending}
                  onScan={(code) => scanLabel(() => code)}
                  onReadSample={() => scanLabel(() => readInsteadOfReader("注射ラベル", patient.id, task))}
                />
              </Step>
            )}
          </>
        )}
        {step >= 2 && isManual && (
          <div className="flex flex-col gap-3 rounded-lg bg-muted px-4 py-3">
            <Notice tone="pending">バーコードで確かめていない実施として残ります。</Notice>
            <div className="grid grid-cols-2 gap-3">
              {manualField("patientNumber", "患者番号")}
              {manualField("rpNumber", "Rp 番号", "number")}
            </div>
            {manualField("performedAt", "実施日時", "datetime-local")}
            {manualField("reason", "バーコードを使えない理由")}
          </div>
        )}
        <Refusal reasons={reasons} />
        {step === 4 && !isManual && (
          <Notice tone="done" title="すべて一致しました">
            薬剤、患者、日付がオーダーと合っています。投薬してから、記録してください。
          </Notice>
        )}
      </div>
      <DialogFooter>
        {step >= 2 && step < 4 && (
          <Button
            variant="ghost"
            className="mr-auto"
            onClick={() => {
              clear();
              setIsManual(!isManual);
            }}
          >
            {isManual ? "バーコードで確かめる" : "バーコードを使えない"}
          </Button>
        )}
        <Button variant="secondary" onClick={onClose}>
          やめる
        </Button>
        <Button disabled={isSending || (isManual ? step < 2 || !manual.rpNumber : step < 4)} onClick={record}>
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
      className="flex flex-col gap-2 rounded-lg bg-muted px-4 py-3 [&_[data-slot=input]]:bg-background"
    >
      <h3 className="font-bold">
        {number}　{title}
      </h3>
      {children}
    </section>
  );
}

/** バーコードリーダーは、番号と Enter を打ち込む */
function ScanInput({
  label,
  disabled,
  onScan,
  onReadSample,
}: {
  label: string;
  disabled: boolean;
  onScan: (code: string) => void;
  onReadSample: () => void;
}) {
  const [value, setValue] = useState("");
  return (
    <form
      className="flex gap-2"
      onSubmit={(event) => {
        event.preventDefault();
        if (value.trim()) onScan(value.trim());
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
      <Button type="button" variant="secondary" disabled={disabled} onClick={onReadSample}>
        リーダーの代わりに読む
      </Button>
    </form>
  );
}

"use client";

import { useId, useState } from "react";
import { Field, OptionSelect } from "@/components/form";
import { SearchList } from "@/components/search-list";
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
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { useFakeStore } from "@/fake/store";
import type { Patient, Session } from "@/fake/types";
import { formatAge, formatTime } from "@/lib/format";

export type ReceptionInput = Pick<Session, "patientId" | "scheduledAt" | "visitPurpose" | "doctor" | "patientMemo">;

type Props = {
  /** 直す受付。渡さないときは新しく作る */
  session?: Session;
  /** 初めから選んでおく患者 */
  patient?: Patient;
  onSave: (input: ReceptionInput) => void;
};

/** D02 受付の登録（UC-016 の手順 1～4） */
export function ReceptionDialog({
  open,
  onOpenChange,
  ...props
}: Props & { open: boolean; onOpenChange: (open: boolean) => void }) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{props.session ? "受付の内容を直す" : "受付を追加"}</DialogTitle>
          <DialogDescription>
            {props.session && props.session.status !== "受付"
              ? "診察が始まったので、直せるのは備考だけです。"
              : "複数の診療科を受診するときは、診療科ごとに 1 件ずつ作ります。"}
          </DialogDescription>
        </DialogHeader>
        <ReceptionForm {...props} />
      </DialogContent>
    </Dialog>
  );
}

type Errors = Partial<Record<"patient" | "scheduledAt" | "visitPurpose" | "doctor", string>>;

function ReceptionForm({ session, patient: initialPatient, onSave }: Props) {
  const { now, patients, sessions, visitPurposes, doctors } = useFakeStore().data;
  const isStarted = session !== undefined && session.status !== "受付";
  const id = useId();
  const [patient, setPatient] = useState(session ? patients.find((p) => p.id === session.patientId) : initialPatient);
  const [scheduledAt, setScheduledAt] = useState(session?.scheduledAt ?? now);
  const [visitPurpose, setVisitPurpose] = useState<string | null>(session?.visitPurpose ?? null);
  const [doctor, setDoctor] = useState<string | null>(session?.doctor ?? null);
  const [patientMemo, setPatientMemo] = useState(session?.patientMemo ?? "");
  // エラーは入力の途中では出さず、保存を押したときにまとめて出す（NFR-031）
  const [errors, setErrors] = useState<Errors>({});

  const sameDay = sessions.filter(
    (s) =>
      s.patientId === patient?.id && s.id !== session?.id && s.scheduledAt.slice(0, 10) === scheduledAt.slice(0, 10),
  );

  function save(event: React.FormEvent) {
    event.preventDefault();
    const found: Errors = {};
    if (!patient) found.patient = "患者を選んでください。";
    if (!scheduledAt) found.scheduledAt = "診療日時を入れてください。";
    if (!visitPurpose) found.visitPurpose = "来院目的を選んでください。";
    else if (sameDay.some((s) => s.visitPurpose === visitPurpose))
      found.visitPurpose = `この患者の${visitPurpose}の受付は、同じ日にすでにあります。`;
    if (!doctor) found.doctor = "担当医を選んでください。";
    setErrors(found);
    if (!patient || !visitPurpose || !doctor || Object.keys(found).length > 0) return;
    onSave({
      patientId: patient.id,
      scheduledAt,
      visitPurpose,
      doctor,
      patientMemo: patientMemo.trim() || undefined,
    });
  }

  return (
    <form onSubmit={save} noValidate className="flex flex-col gap-4">
      <Field id={`${id}-patient`} label="患者" error={errors.patient}>
        {patient ? (
          <div className="flex items-center rounded-lg bg-row-selected py-2 pr-2 pl-3.5">
            <span className="mr-3 text-[0.9375rem] font-bold">{patient.name}</span>
            <span className="text-xs text-muted-foreground">{describe(patient, now)}</span>
            {!session && (
              <Button variant="ghost" size="xs" className="ml-auto text-info" onClick={() => setPatient(undefined)}>
                選び直す
              </Button>
            )}
          </div>
        ) : (
          <SearchList
            id={`${id}-patient`}
            label="患者"
            items={patients}
            fields={(p) => [p.patientNumber, p.name, p.kana]}
            itemKey={(p) => p.id}
            placeholder="患者番号、氏名、カナで探す"
            invalid={!!errors.patient}
            onSelect={setPatient}
          >
            {(p) => (
              <>
                <span className="font-bold">{p.name}</span>
                <span className="text-xs text-muted-foreground">{describe(p, now)}</span>
              </>
            )}
          </SearchList>
        )}
        {sameDay.length > 0 && (
          <p className="rounded-lg bg-info-soft px-3.5 py-2 text-[0.8125rem] text-info">
            同じ日の受付があります：
            {sameDay.map((s) => `${formatTime(s.scheduledAt)} ${s.visitPurpose}（${s.status}）`).join("、")}
          </p>
        )}
      </Field>

      <Field id={`${id}-scheduled-at`} label="診療日時" error={errors.scheduledAt}>
        <Input
          id={`${id}-scheduled-at`}
          type="datetime-local"
          value={scheduledAt}
          disabled={isStarted}
          aria-invalid={!!errors.scheduledAt}
          onChange={(event) => setScheduledAt(event.target.value)}
        />
      </Field>

      <div className="grid grid-cols-2 gap-4">
        <Field id={`${id}-purpose`} label="来院目的" error={errors.visitPurpose}>
          <OptionSelect
            id={`${id}-purpose`}
            value={visitPurpose}
            options={visitPurposes}
            disabled={isStarted}
            invalid={!!errors.visitPurpose}
            onChange={setVisitPurpose}
          />
        </Field>
        <Field id={`${id}-doctor`} label="担当医" error={errors.doctor}>
          <OptionSelect
            id={`${id}-doctor`}
            value={doctor}
            options={doctors}
            disabled={isStarted}
            invalid={!!errors.doctor}
            onChange={setDoctor}
          />
        </Field>
      </div>

      <Field id={`${id}-memo`} label="当日の患者備考（この受付だけに残ります）">
        <Textarea
          id={`${id}-memo`}
          maxLength={500}
          className="bg-paper"
          value={patientMemo}
          onChange={(event) => setPatientMemo(event.target.value)}
        />
      </Field>

      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button type="submit">保存</Button>
      </DialogFooter>
    </form>
  );
}

function describe(patient: Patient, now: string) {
  return `${patient.patientNumber}　${patient.kana}　${formatAge(patient.birthDate, now)} ${patient.sex}`;
}

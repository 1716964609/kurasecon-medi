"use client";

import { useId, useState } from "react";
import { Field, OptionSelect } from "@/components/form";
import { YES, type FormValues } from "@/components/form-dialog";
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
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { describePatient, PatientSearch } from "@/features/patient/patient-search";
import { graphql } from "@/gql";
import type { SessionRowFragment } from "@/gql/graphql";
import { formatTime, toLocal, toOffset } from "@/lib/format";
import { useDoctors, useVisitPurposes } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const REGISTER_SESSION = graphql(`
  mutation RegisterSession($patientId: Long!, $input: SessionInput!) {
    registerSession(patientId: $patientId, input: $input) {
      session {
        id
      }
    }
  }
`);

const UPDATE_SESSION = graphql(`
  mutation UpdateSession($id: Long!, $input: SessionInput!) {
    updateSession(id: $id, input: $input) {
      session {
        id
      }
    }
  }
`);

const SAME_DAY_SESSIONS = graphql(`
  query SameDaySessions($on: Date!, $patientId: Long!) {
    sessions(on: $on, patientId: $patientId) {
      session {
        id
        status
        scheduledAt
      }
      visitPurpose {
        name
      }
    }
  }
`);

/** 受け付ける患者。detail は番号や年齢 */
export type ReceivedPatient = { id: number; name: string; detail: string };

type Props = {
  now: string;
  /** 直す受付。渡さないときは新しく作る */
  session?: SessionRowFragment;
  /** 初めから選んでおく患者 */
  patient?: ReceivedPatient;
  onClose: () => void;
  onSaved?: (sessionId: number) => void;
};

/** D02 受付の登録（UC-016 の手順 1～4） */
export function ReceptionDialog(props: Props) {
  return (
    <Dialog open onOpenChange={(open) => !open && props.onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{props.session ? "受付の内容を直す" : "受付を追加"}</DialogTitle>
          <DialogDescription>
            {props.session && props.session.session.status !== "受付"
              ? "診察が始まったので、直せるのは備考と実日数だけです。"
              : "複数の診療科を受診するときは、診療科ごとに 1 件ずつ作ります。"}
          </DialogDescription>
        </DialogHeader>
        <ReceptionForm {...props} />
      </DialogContent>
    </Dialog>
  );
}

function ReceptionForm({ now, session: editing, patient: initialPatient, onClose, onSaved }: Props) {
  const id = useId();
  const act = useAction();
  const { isSending, error: refusal, submit } = useSubmit();
  const isStarted = editing !== undefined && editing.session.status !== "受付";
  const [patient, setPatient] = useState(
    editing
      ? { id: editing.patient.id, name: editing.patient.name, detail: editing.patient.patientNumber }
      : initialPatient,
  );
  const [values, setValues] = useState<FormValues>({
    scheduledAt: editing ? toLocal(editing.session.scheduledAt) : now,
    visitPurposeId: editing ? String(editing.visitPurpose.id) : "",
    doctorId: editing ? String(editing.doctor.id) : "",
    patientMemo: editing?.session.patientMemo ?? "",
    countsAsVisitDay: editing && !editing.session.countsAsVisitDay ? "" : YES,
  });
  // エラーは入力の途中では出さず、保存を押したときにまとめて出す（NFR-031）
  const [errors, setErrors] = useState<FormValues>({});
  const change = (name: string) => (value: string) => setValues((current) => ({ ...current, [name]: value }));

  const date = values.scheduledAt.slice(0, 10) || now.slice(0, 10);
  const purposes = useVisitPurposes(date);
  const doctors = useDoctors(date);

  function save(event: React.FormEvent) {
    event.preventDefault();
    const found: FormValues = {
      ...(!patient && { patient: "患者を選んでください。" }),
      ...(!values.scheduledAt && { scheduledAt: "診療日時を入れてください。" }),
      ...(!values.visitPurposeId && { visitPurposeId: "来院目的を選んでください。" }),
      ...(!values.doctorId && { doctorId: "担当医を選んでください。" }),
    };
    setErrors(found);
    if (!patient || Object.keys(found).length > 0) return;
    const input = {
      scheduledAt: toOffset(values.scheduledAt),
      visitPurposeId: Number(values.visitPurposeId),
      doctorId: Number(values.doctorId),
      patientMemo: values.patientMemo.trim() || null,
      countsAsVisitDay: values.countsAsVisitDay === YES,
    };
    submit(async () => {
      const saved = editing
        ? (await act(UPDATE_SESSION, { id: editing.session.id, input })).updateSession
        : (await act(REGISTER_SESSION, { patientId: patient.id, input })).registerSession;
      onSaved?.(saved.session.id);
      onClose();
    });
  }

  return (
    <form onSubmit={save} noValidate className="flex flex-col gap-4">
      <Field id={`${id}-patient`} label="患者" error={errors.patient}>
        {patient ? (
          <div className="flex items-center rounded-lg bg-row-selected py-2 pr-2 pl-3.5">
            <span className="mr-3 text-[0.9375rem] font-bold">{patient.name}</span>
            <span className="text-xs text-muted-foreground">{patient.detail}</span>
            {!editing && (
              <Button variant="ghost" size="xs" className="ml-auto text-info" onClick={() => setPatient(undefined)}>
                選び直す
              </Button>
            )}
          </div>
        ) : (
          <PatientSearch
            id={`${id}-patient`}
            invalid={!!errors.patient}
            onSelect={(choice) =>
              setPatient({ id: choice.patient.id, name: choice.patient.name, detail: describePatient(choice) })
            }
          />
        )}
        {patient && <SameDayNote date={date} patientId={patient.id} exceptId={editing?.session.id} />}
      </Field>

      <Field id={`${id}-scheduled-at`} label="診療日時" error={errors.scheduledAt}>
        <Input
          id={`${id}-scheduled-at`}
          type="datetime-local"
          value={values.scheduledAt}
          disabled={isStarted}
          aria-invalid={!!errors.scheduledAt}
          onChange={(event) => change("scheduledAt")(event.target.value)}
        />
      </Field>

      <div className="grid grid-cols-2 gap-4">
        <Field id={`${id}-purpose`} label="来院目的" error={errors.visitPurposeId}>
          <OptionSelect
            id={`${id}-purpose`}
            value={values.visitPurposeId || null}
            options={purposes}
            disabled={isStarted}
            invalid={!!errors.visitPurposeId}
            onChange={(value) => change("visitPurposeId")(value ?? "")}
          />
        </Field>
        <Field id={`${id}-doctor`} label="担当医" error={errors.doctorId}>
          <OptionSelect
            id={`${id}-doctor`}
            value={values.doctorId || null}
            options={doctors}
            disabled={isStarted}
            invalid={!!errors.doctorId}
            onChange={(value) => change("doctorId")(value ?? "")}
          />
        </Field>
      </div>

      <Field id={`${id}-memo`} label="当日の患者備考（この受付だけに残ります）">
        <Textarea
          id={`${id}-memo`}
          maxLength={500}
          className="bg-paper"
          value={values.patientMemo}
          onChange={(event) => change("patientMemo")(event.target.value)}
        />
      </Field>
      <label className="flex items-center gap-2">
        <input
          type="checkbox"
          className="size-4.5 accent-primary"
          checked={values.countsAsVisitDay === YES}
          onChange={(event) => change("countsAsVisitDay")(event.target.checked ? YES : "")}
        />
        実日数に数える
      </label>

      {refusal && <Notice tone="problem">{refusal}</Notice>}
      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button type="submit" disabled={isSending}>
          保存
        </Button>
      </DialogFooter>
    </form>
  );
}

function SameDayNote({ date, patientId, exceptId }: { date: string; patientId: number; exceptId?: number }) {
  const { data } = useData(SAME_DAY_SESSIONS, { on: date, patientId });
  const others = data?.sessions.filter(({ session }) => session.id !== exceptId) ?? [];
  if (others.length === 0) return null;
  return (
    <p className="rounded-lg bg-info-soft px-3.5 py-2 text-[0.8125rem] text-info">
      同じ日の受付があります：
      {others
        .map(
          (other) => `${formatTime(other.session.scheduledAt)} ${other.visitPurpose.name}（${other.session.status}）`,
        )
        .join("、")}
    </p>
  );
}

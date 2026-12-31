"use client";

import { IdCardIcon, PlusIcon } from "lucide-react";
import { useState } from "react";
import { FilterSelect } from "@/components/filter-select";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { nextId, useFakeStore } from "@/fake/store";
import { SESSION_STATUSES, type Patient, type Qualification, type Session } from "@/fake/types";
import { formatDate, minutesBetween } from "@/lib/format";
import { matchesSearch } from "@/lib/search";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { CardDialog } from "./card-dialog";
import { DeclarationDialog } from "./declaration-dialog";
import { QualificationDialog } from "./qualification-dialog";
import { ReceptionDialog, type ReceptionInput } from "./reception-dialog";
import { ReceptionTable } from "./reception-table";
import { SessionPanel } from "./session-panel";

/** バックエンドにつながないときの S03 外来受付 */
export function SampleReceptionScreen() {
  const { data, update } = useFakeStore();
  const { sessions, patients } = data;
  // 氏名は個人情報なので URL に入れない（NFR-030）
  const [keyword, setKeyword] = useState("");
  const [isAdding, setIsAdding] = useState(false);
  const [isEditing, setIsEditing] = useState(false);
  const [isCheckingQualification, setIsCheckingQualification] = useState(false);
  const [isDeclaring, setIsDeclaring] = useState(false);
  const [isReadingCard, setIsReadingCard] = useState(false);
  const [receivedPatient, setReceivedPatient] = useState<Patient>();
  const { params, setParam } = useUrlFilters();

  const today = data.now.slice(0, 10);
  const status = params.get("status") ?? ALL;
  const visitPurpose = params.get("purpose") ?? ALL;
  const doctor = params.get("doctor") ?? ALL;
  const date = params.get("date") ?? today;

  const patientsById = new Map(patients.map((patient) => [patient.id, patient]));
  const patientOf = (session: Session) => patientsById.get(session.patientId)!;

  // 件数は、状態以外の条件で絞り込んだあとの数にする
  const candidates = sessions
    .filter((session) => session.scheduledAt.startsWith(date))
    .filter((session) => visitPurpose === ALL || session.visitPurpose === visitPurpose)
    .filter((session) => doctor === ALL || session.doctor === doctor)
    .filter((session) => {
      const patient = patientOf(session);
      return matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana);
    })
    .sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt));
  const rows = candidates.filter((session) => status === ALL || session.status === status);
  const selected = rows.find((session) => session.id === params.get("selected"));

  const waiting = sessions.filter((s) => s.status === "受付" && s.scheduledAt.startsWith(today));
  const longestWait = Math.max(0, ...waiting.map((s) => minutesBetween(s.scheduledAt, data.now)));

  function add(input: ReceptionInput) {
    const id = nextId(sessions);
    update((d) => ({
      sessions: [...d.sessions, { ...input, id, status: "受付", qualification: { state: "未確認" } }],
    }));
    setIsAdding(false);
    setParam("selected", id);
  }

  function openReception(patient?: Patient) {
    setReceivedPatient(patient);
    setIsAdding(true);
  }

  function cancel(session: Session) {
    update((d) => ({ sessions: d.sessions.filter((s) => s.id !== session.id) }));
    setParam("selected", null);
  }

  function change(session: Session, values: Partial<Session>) {
    update((d) => ({ sessions: d.sessions.map((s) => (s.id === session.id ? { ...s, ...values } : s)) }));
  }

  function setQualification(session: Session, qualification: Qualification) {
    change(session, { qualification });
  }

  /** 応答はシミュレーター（S38）で選ぶ（C-003） */
  function checkQualification(session: Session) {
    const response = data.simulators.資格確認;
    if (response !== "無応答") {
      const result = response === "成功" ? "一致" : "無効";
      const { patientId } = session;
      update((d) => ({
        qualificationChecks: [
          ...d.qualificationChecks,
          {
            id: nextId(d.qualificationChecks),
            patientId,
            at: d.now,
            by: d.currentStaff,
            method: "マイナンバーカード",
            result,
          },
        ],
      }));
    }
    setQualification(
      session,
      response === "無応答"
        ? { state: "応答なし" }
        : { state: response === "成功" ? "一致" : "無効", checkedAt: data.now },
    );
  }

  /** 職員が更新を選んだときだけ、登録内容を書きかえる（BR-032） */
  function applyQualification(session: Session) {
    if (session.qualification.state !== "変更あり") return;
    const { checked, checkedAt } = session.qualification;
    update((d) => ({
      patients: d.patients.map((p) => (p.id === session.patientId ? { ...p, insurance: checked } : p)),
    }));
    setQualification(session, { state: "一致", checkedAt });
    setIsCheckingQualification(false);
  }

  return (
    <ListLayout
      title="外来"
      panelLabel="選んだ患者"
      menu={[ALL, ...SESSION_STATUSES].map((label) => (
        <ListMenuItem
          key={label}
          label={label}
          count={label === ALL ? candidates.length : candidates.filter((s) => s.status === label).length}
          selected={status === label}
          onSelect={() => setParam("status", label === ALL ? null : label)}
        />
      ))}
      filters={
        <>
          <Input
            type="search"
            aria-label="患者を探す"
            placeholder="患者番号、氏名"
            className="bg-background"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <Input
            type="date"
            aria-label="日付"
            className="bg-background"
            value={date}
            onChange={(event) => {
              const value = event.target.value;
              setParam("date", value === "" || value === today ? null : value);
            }}
          />
          <FilterSelect
            label="来院目的"
            value={visitPurpose}
            options={data.visitPurposes}
            onChange={(value) => setParam("purpose", value)}
          />
          <FilterSelect
            label="担当医"
            value={doctor}
            options={data.doctors}
            onChange={(value) => setParam("doctor", value)}
          />
        </>
      }
      panel={
        <SessionPanel
          key={selected?.id}
          session={selected}
          patient={selected && patientOf(selected)}
          today={today}
          onCheckQualification={checkQualification}
          onOpenQualification={() => setIsCheckingQualification(true)}
          onDeclare={() => setIsDeclaring(true)}
          onStartConsultation={(session) => change(session, { status: "診察中" })}
          onEdit={() => setIsEditing(true)}
          onCancel={cancel}
        />
      }
    >
      <div className="mb-3.5 flex items-center gap-3.5">
        <h2 className="font-heading text-[1.375rem] font-semibold">
          {date === today ? "今日の受付" : `${formatDate(date)} の受付`}
        </h2>
        <p className="text-xs text-muted-foreground">
          {rows.length}件{date === today && waiting.length > 0 && `　待ち時間は最長 ${longestWait} 分`}
        </p>
        <Button variant="secondary" className="ml-auto h-9.5 px-5" onClick={() => setIsReadingCard(true)}>
          <IdCardIcon data-icon="inline-start" aria-hidden />
          カードで受付
        </Button>
        <Button className="-ml-1 h-9.5 px-5 font-bold" onClick={() => openReception()}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          受付を追加
        </Button>
      </div>

      <ReceptionTable
        sessions={rows}
        patientOf={patientOf}
        today={today}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
      />

      <ReceptionDialog open={isAdding} onOpenChange={setIsAdding} patient={receivedPatient} onSave={add} />
      <CardDialog
        open={isReadingCard}
        onOpenChange={setIsReadingCard}
        onFound={(patient) => {
          setIsReadingCard(false);
          openReception(patient);
        }}
      />
      {selected && isDeclaring && (
        <DeclarationDialog
          patient={patientOf(selected)}
          declaration={selected.qualification.state === "資格未確認" ? selected.qualification.declaration : undefined}
          onClose={() => setIsDeclaring(false)}
          onSave={(declaration) => {
            setQualification(selected, { state: "資格未確認", declaredAt: data.now, declaration });
            setIsDeclaring(false);
          }}
        />
      )}
      {selected && (
        <ReceptionDialog
          open={isEditing}
          onOpenChange={setIsEditing}
          session={selected}
          onSave={(input) => {
            change(selected, input);
            setIsEditing(false);
          }}
        />
      )}
      {selected && (
        <QualificationDialog
          open={isCheckingQualification}
          onOpenChange={setIsCheckingQualification}
          session={selected}
          patient={patientOf(selected)}
          onApply={() => applyQualification(selected)}
        />
      )}
    </ListLayout>
  );
}

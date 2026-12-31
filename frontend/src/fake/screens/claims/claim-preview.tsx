"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { FormDialog, type FormValues } from "@/components/form-dialog";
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
import type { FakeData } from "@/fake/data";
import { nextId, useFakeStore } from "@/fake/store";
import type { Claim, ClaimNote } from "@/fake/types";
import { ALL_RECEIPTS, receiptOptions } from "@/fake/screens/patient/combinations";
import { countOf, isBundled } from "@/fake/screens/inpatient-billing/totals";
import { formatDate, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { checkClaim, diseasesOf, notesOf } from "./check-claim";

const PURPOSES = ["請求用", "点検用"] as const;

/** D15 レセプトのプレビュー（UC-068） */
export function ClaimPreview({ claim, onClose }: { claim: Claim; onClose: () => void }) {
  const { data, update } = useFakeStore();
  const [purpose, setPurpose] = useState<(typeof PURPOSES)[number]>("請求用");
  const [isAddingNote, setIsAddingNote] = useState(false);

  const patient = data.patients.find((p) => p.id === claim.patientId)!;
  const problems = checkClaim(data, claim);
  const notes = notesOf(data, claim);
  const lines = linesOf(data, claim, purpose === "点検用");

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-3rem)] flex-col sm:max-w-5xl">
        <DialogHeader>
          <DialogTitle>レセプトのプレビュー</DialogTitle>
          <DialogDescription>
            {formatMonth(claim.month)}診療分　{claim.scope}　{claim.payer}
          </DialogDescription>
        </DialogHeader>
        <div className="grid min-h-0 grid-cols-[1fr_16rem] gap-5 overflow-y-auto">
          <div className="flex flex-col gap-4 bg-white p-6 text-black ring-1 ring-border">
            <div className="grid grid-cols-2 gap-3 border-b border-neutral-400 pb-3">
              <div>
                <p className="text-lg font-bold">{patient.name}</p>
                <p>
                  {patient.birthDate && `${formatDate(patient.birthDate)}生`}　{patient.sex}
                </p>
              </div>
              <dl className="grid grid-cols-[auto_1fr] gap-x-3 text-right">
                <dt className="text-left">保険</dt>
                <dd>{claim.insurance}</dd>
                <dt className="text-left">診療実日数</dt>
                <dd>{claim.actualDays}日</dd>
                <dt className="text-left">合計</dt>
                <dd className="font-bold">{formatNumber(claim.totalPoints)}点</dd>
              </dl>
            </div>
            <section>
              <h3 className="mb-1 font-bold">傷病名</h3>
              {diseasesOf(data, claim).map((disease, index) => (
                <p key={disease.id} className="flex justify-between">
                  <span>
                    （{index + 1}）{disease.displayName}
                    {disease.isMain && "（主）"}
                  </span>
                  <span>
                    {formatShortDate(disease.startDate)}　{disease.outcome}
                  </span>
                </p>
              ))}
            </section>
            <section>
              <h3 className="mb-1 font-bold">摘要</h3>
              {lines.length === 0 && <p>見本の明細はありません。</p>}
              <table className="w-full">
                <tbody>
                  {lines.map((line, index) => (
                    <tr key={index}>
                      <td className="w-10 align-top">{line.code}</td>
                      <td>
                        {line.name}
                        {line.isReference && "（院外処方。点検用だけに出ます）"}
                      </td>
                      <td className="w-28 text-right">
                        {line.isReference ? "―" : `${formatNumber(line.points)} × ${line.count}`}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {notes.map((note) => (
                <p key={note.id} className="mt-2 whitespace-pre-wrap">
                  〔{note.kind}
                  {note.category && `　${note.category}`}〕{note.content}
                </p>
              ))}
            </section>
          </div>
          <div className="flex flex-col gap-3">
            <Chips label="用途" options={PURPOSES} value={purpose} onChange={setPurpose} />
            {purpose === "点検用" && <Notice tone="info">点検用は、請求には使えません。</Notice>}
            {problems.map((problem) => (
              <Notice key={problem.type} tone={problem.isBlocking ? "problem" : "pending"} title={problem.type}>
                {problem.message}
              </Notice>
            ))}
            {problems.length === 0 && <Notice tone="done">見つかった問題はありません。</Notice>}
            <h3 className="mt-2 font-bold">書き足したこと</h3>
            <ul className="divide-y rounded-lg bg-muted px-4 py-1">
              {notes.map((note) => (
                <li key={note.id} className="flex items-center justify-between py-2">
                  <span>
                    {note.kind}
                    <span className="block text-xs text-muted-foreground">{note.receipt ?? ALL_RECEIPTS}</span>
                  </span>
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-muted-foreground"
                    onClick={() => update((d) => ({ claimNotes: d.claimNotes.filter((n) => n.id !== note.id) }))}
                  >
                    消す
                  </Button>
                </li>
              ))}
              {notes.length === 0 && <li className="py-2 text-muted-foreground">まだありません。</li>}
            </ul>
            <Button variant="secondary" onClick={() => setIsAddingNote(true)}>
              書き足す
            </Button>
          </div>
        </div>
        <DialogFooter>
          <Button onClick={onClose}>閉じる</Button>
        </DialogFooter>
        <NoteDialog
          open={isAddingNote}
          claim={claim}
          receipts={receiptOptions(data, patient, `${claim.month}-28`).slice(0, -1)}
          onClose={() => setIsAddingNote(false)}
          onSave={(note) => {
            update((d) => ({ claimNotes: [...d.claimNotes, { ...note, id: nextId(d.claimNotes) }] }));
            setIsAddingNote(false);
          }}
        />
      </DialogContent>
    </Dialog>
  );
}

type Line = { code: string; name: string; points: number; count: number; isReference?: boolean };

function linesOf(data: FakeData, claim: Claim, includesOutside: boolean): Line[] {
  if (claim.scope === "入院") {
    return data.costCalendars
      .filter(
        (c) =>
          c.month === claim.month &&
          data.hospitalizations.find((h) => h.id === c.hospitalizationId)?.patientId === claim.patientId,
      )
      .flatMap((c) => c.rows.filter((row) => row.unit === "点" && !isBundled(row)))
      .map((row) => ({ code: row.code, name: row.name, points: row.unitPrice, count: countOf(row) }));
  }
  const sessionIds = data.sessions
    .filter((s) => s.patientId === claim.patientId && s.scheduledAt.startsWith(claim.month))
    .map((s) => s.id);
  const units = data.accountings.filter((a) => sessionIds.includes(a.sessionId)).flatMap((a) => a.units);
  const outside = data.orders.flatMap((o) =>
    includesOutside && o.kind === "処方" && o.dispensing === "院外" && sessionIds.includes(o.sessionId ?? "")
      ? o.rps.flatMap((rp) => rp.items.map((item) => item.medicine.name))
      : [],
  );
  return [
    ...units.map(({ code, name, points, count }) => ({ code, name, points, count })),
    ...outside.map((name) => ({ code: "80", name, points: 0, count: 1, isReference: true })),
  ];
}

const SPECIAL_NOTES = ["02 長", "03 長処", "10 第三", "26 区ア", "27 区イ", "28 区ウ", "29 区エ", "30 区オ"];

function NoteDialog({
  open,
  claim,
  receipts,
  onClose,
  onSave,
}: {
  open: boolean;
  claim: Claim;
  receipts: string[];
  onClose: () => void;
  onSave: (note: Omit<ClaimNote, "id">) => void;
}) {
  const isKind = (kind: string) => (values: FormValues) => values.kind === kind;
  return (
    <FormDialog
      open={open}
      onOpenChange={(next) => !next && onClose()}
      title="レセプトに書き足す"
      description="期間の中の月には、毎月自動で出ます。"
      fields={[
        { name: "kind", label: "種類", type: "select", options: ["摘要欄", "症状詳記", "特記事項"], required: true },
        {
          name: "category",
          label: "詳記の区分",
          type: "select",
          options: ["01 主たる症状", "02 治療行為の必要性", "03 検査の所見", "90 そのほか"],
          required: true,
          when: isKind("症状詳記"),
        },
        {
          name: "special",
          label: "特記事項",
          type: "select",
          options: SPECIAL_NOTES,
          required: true,
          when: isKind("特記事項"),
        },
        {
          name: "content",
          label: "内容",
          type: "textarea",
          required: true,
          when: (values) => values.kind !== "特記事項",
        },
        { name: "receipt", label: "載せるレセプト", type: "select", options: receipts, required: true },
        { name: "startMonth", label: "開始月", type: "month", required: true, width: "half" },
        { name: "endMonth", label: "終了月", type: "month", width: "half" },
      ]}
      initial={{
        kind: "摘要欄",
        receipt: receipts.includes(claim.insurance) ? claim.insurance : ALL_RECEIPTS,
        startMonth: claim.month,
        endMonth: claim.month,
      }}
      validate={({ startMonth, endMonth }) => ({
        endMonth: endMonth && endMonth < startMonth ? "開始月より前にはできません。" : undefined,
      })}
      onSave={(values) =>
        onSave({
          patientId: claim.patientId,
          scope: claim.scope,
          kind: values.kind as ClaimNote["kind"],
          category: values.category,
          content: values.content ?? values.special,
          receipt: values.receipt === ALL_RECEIPTS ? undefined : values.receipt,
          startMonth: values.startMonth,
          endMonth: values.endMonth || undefined,
        })
      }
    />
  );
}

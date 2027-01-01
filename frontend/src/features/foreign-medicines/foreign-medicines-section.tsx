"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { usePatientLanguage } from "@/features/languages/language";
import { graphql } from "@/gql";
import { formatShortDate } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { CheckDialog } from "./check-dialog";
import { nameOf, usePatientForeignMedicines, type PatientForeignMedicine } from "./foreign-medicine";
import { PatientConfirmView } from "./patient-confirm-view";
import { ReadDialog } from "./read-dialog";

const END = graphql(`
  mutation EndForeignMedicine($id: Long!, $endedOn: Date) {
    endForeignMedicine(id: $id, endedOn: $endedOn) {
      ...PatientForeignMedicineFields
    }
  }
`);

const STATUS_VARIANT = { 確認待ち: "pending", 患者確認済: "pending", 確認済: "done", 成分不明: "problem" } as const;

type Opened = { dialog: "患者" | "薬剤師" | "終わり"; view: PatientForeignMedicine };

/** S11 の「海外の薬」（UC-100） */
export function ForeignMedicinesSection({ patientId, today }: { patientId: number; today: string }) {
  const act = useAction();
  const query = usePatientForeignMedicines(patientId);
  const language = usePatientLanguage(patientId).data?.patientLanguage.spokenLanguage ?? "日本語";
  const [isAdding, setIsAdding] = useState(false);
  const [opened, setOpened] = useState<Opened | null>(null);
  const close = () => setOpened(null);

  return (
    <Section
      title="海外の薬"
      actions={
        <Button variant="secondary" size="sm" onClick={() => setIsAdding(true)}>
          箱の写真から足す
        </Button>
      }
    >
      <Loaded query={query}>
        {({ patientForeignMedicines: medicines }) =>
          medicines.length === 0 ? (
            <p className="text-muted-foreground">登録はありません。</p>
          ) : (
            <ul className="flex flex-col gap-3">
              {medicines.map((view) => (
                <li key={view.record.id}>
                  <MedicineCard view={view} onOpen={(dialog) => setOpened({ dialog, view })} />
                </li>
              ))}
            </ul>
          )
        }
      </Loaded>
      {isAdding && <ReadDialog patientId={patientId} onClose={() => setIsAdding(false)} />}
      {opened?.dialog === "患者" && <PatientConfirmView view={opened.view} language={language} onClose={close} />}
      {opened?.dialog === "薬剤師" && <CheckDialog view={opened.view} today={today} onClose={close} />}
      {opened?.dialog === "終わり" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title={nameOf(opened.view)}
          description="空にすると、飲んでいることに戻ります。"
          fields={[{ name: "endedOn", label: "飲み終わった日", type: "date" }]}
          initial={{ endedOn: opened.view.record.endedOn ?? today }}
          onSave={async ({ endedOn }) => {
            await act(END, { id: opened.view.record.id, endedOn: endedOn || null });
            close();
          }}
        />
      )}
    </Section>
  );
}

function MedicineCard({ view, onOpen }: { view: PatientForeignMedicine; onOpen: (dialog: Opened["dialog"]) => void }) {
  const staffName = useStaffName();
  const { record, medicine } = view;
  return (
    <article className="flex flex-col gap-2.5 rounded-lg bg-muted px-5 py-4">
      <header className="flex flex-wrap items-center gap-2">
        <h3 className="text-[0.9375rem] font-bold">{nameOf(view)}</h3>
        <Badge variant={STATUS_VARIANT[record.status]}>{record.status}</Badge>
        {medicine?.medicine.isTraditional && <Badge variant="secondary">伝統薬</Badge>}
        {record.endedOn && <Badge variant="outline">{formatShortDate(record.endedOn)} まで</Badge>}
        <div className="ml-auto flex gap-1.5">
          {record.status === "確認待ち" && (
            <Button size="sm" variant="secondary" onClick={() => onOpen("患者")}>
              患者に確かめてもらう
            </Button>
          )}
          {record.status !== "確認待ち" && (
            <Button size="sm" variant="secondary" onClick={() => onOpen("薬剤師")}>
              {record.status === "患者確認済" ? "成分を確かめる" : "確かめ直す"}
            </Button>
          )}
          <Button size="sm" variant="ghost" onClick={() => onOpen("終わり")}>
            飲み終わった
          </Button>
        </div>
      </header>
      {medicine ? (
        <>
          <p className="text-xs text-muted-foreground">
            {[
              medicine.medicine.country,
              medicine.medicine.genericName,
              medicine.medicine.dosageForm,
              medicine.medicine.approvalNumber,
            ]
              .filter(Boolean)
              .join("　")}
          </p>
          <Matches view={view} />
          {medicine.needsReview && (
            <Notice tone="pending">
              辞書の内容を確かめてから、1 年を過ぎています。公式の説明書で、もう一度確かめてください。
            </Notice>
          )}
          <p className="text-xs text-muted-foreground">
            {formatShortDate(medicine.medicine.checkedOn)} {staffName(medicine.medicine.checkedBy)} が「
            {medicine.medicine.sourceName}」で確認
            {medicine.medicine.sourceUrl && (
              <a
                href={medicine.medicine.sourceUrl}
                target="_blank"
                rel="noreferrer"
                className="ml-2 text-info underline underline-offset-4"
              >
                資料を開く
              </a>
            )}
          </p>
        </>
      ) : (
        <p>
          {record.status === "成分不明" ? "成分は分かりません。" : "患者と薬剤師が確かめるまで、成分は出しません。"}
        </p>
      )}
      {record.usageByPatient && <p>患者の話：{record.usageByPatient}</p>}
    </article>
  );
}

/** 成分ごとに、同じ成分の採用薬、今の処方、アレルギーを並べる。良し悪しは書かない（BR-466） */
export function Matches({ view: { medicine, matches } }: { view: PatientForeignMedicine }) {
  return (
    <ul className="flex flex-col gap-2">
      {matches.map(({ ingredientName, facilityMedicineName, currentOrders, allergyNames }) => (
        <li key={ingredientName} className="flex flex-col gap-1 rounded-lg bg-background px-4 py-2.5">
          <p>
            <span className="font-bold">{ingredientName}</span>
            <span className="ml-2 text-xs text-muted-foreground">
              {medicine?.ingredients.find(({ name }) => name === ingredientName)?.strength ??
                (medicine?.medicine.isTraditional ? "含量では比べられません" : "")}
            </span>
          </p>
          <p>{facilityMedicineName ? `同じ成分の採用薬：${facilityMedicineName}` : "同じ成分の採用薬はありません"}</p>
          {currentOrders.length > 0 && (
            <Notice tone="problem">同じ成分を含む、今のオーダー：{currentOrders.join("、")}</Notice>
          )}
          {allergyNames.length > 0 && <Notice tone="problem">登録済みのアレルギー：{allergyNames.join("、")}</Notice>}
        </li>
      ))}
    </ul>
  );
}

"use client";

import { useState } from "react";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { NameDialog } from "@/features/languages/name-dialog";
import { usePatientLanguage } from "@/features/languages/language";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { TravelInsuranceStatementQuery } from "@/gql/graphql";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const STATEMENT = graphql(`
  query TravelInsuranceStatement($sessionId: Long!) {
    travelInsuranceStatement(sessionId: $sessionId) {
      institutionName
      institutionAddress
      institutionPhoneNumber
      patientNumber
      romanName
      officialName
      birthDate
      visitedOn
      issuedOn
      lines {
        section
        sectionInEnglish
        amount
      }
      diseaseNames
      totalAmount
      paidAmount
    }
  }
`);

const SAVE = graphql(`
  mutation SaveTravelInsuranceStatement($sessionId: Long!) {
    saveTravelInsuranceStatement(sessionId: $sessionId) {
      id
    }
  }
`);

type Statement = TravelInsuranceStatementQuery["travelInsuranceStatement"];

/** 言語かほかの表記を登録した患者にだけ、ボタンを出す（NFR-065） */
export function TravelStatementButton({ patientId, sessionId }: { patientId: number; sessionId: number }) {
  const language = usePatientLanguage(patientId).data?.patientLanguage;
  const [isOpen, setIsOpen] = useState(false);
  if (!language?.spokenLanguage && !language?.names.length) return null;
  return (
    <>
      <Button variant="secondary" size="sm" onClick={() => setIsOpen(true)}>
        旅行保険の明細
      </Button>
      {isOpen && <TravelStatement patientId={patientId} sessionId={sessionId} onClose={() => setIsOpen(false)} />}
    </>
  );
}

/** 旅行保険に出す明細（UC-104）。英語にするのは分類だけ（BR-483）、金額は円だけ（BR-484） */
function TravelStatement({
  patientId,
  sessionId,
  onClose,
}: {
  patientId: number;
  sessionId: number;
  onClose: () => void;
}) {
  const act = useAction();
  const query = useData(STATEMENT, { sessionId });
  const { isSending, reasons, submit } = useSubmit();
  const [isPrinting, setIsPrinting] = useState(false);
  const statement = query.data?.travelInsuranceStatement;

  if (statement && !statement.romanName) {
    return <NameDialog target={{ kind: "ローマ字", source: "旅券" }} patientId={patientId} onClose={onClose} />;
  }
  if (statement && isPrinting) {
    return (
      <PrintDialog
        open
        onOpenChange={onClose}
        title="旅行保険の明細"
        fileName={["旅行保険の明細", statement.patientNumber, statement.visitedOn]}
      >
        <Sheet statement={statement} />
      </PrintDialog>
    );
  }
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-3rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>旅行保険の明細</DialogTitle>
          <DialogDescription>
            ローマ字の氏名が、旅券と同じかを確かめてください。渡した明細は、患者のファイルに残ります。
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ travelInsuranceStatement }) => (
            <div className="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto rounded-lg bg-white p-8 text-black ring-1 ring-border">
              <Sheet statement={travelInsuranceStatement} />
            </div>
          )}
        </Loaded>
        <Notice tone="info">保険の会社の用紙があるときは、医師が書く欄を医師に頼んでください。</Notice>
        <Refusal reasons={reasons} />
        <Button
          className="self-end"
          disabled={!statement || isSending}
          onClick={() =>
            submit(async () => {
              await act(SAVE, { sessionId });
              setIsPrinting(true);
            })
          }
        >
          残して印刷に進む
        </Button>
      </DialogContent>
    </Dialog>
  );
}

function Sheet({ statement }: { statement: Statement }) {
  const rows: [string, string][] = [
    ["氏名 / Name", `${statement.romanName}（${statement.officialName}）`],
    ["患者番号 / Patient No.", statement.patientNumber],
    ["生年月日 / Date of birth", statement.birthDate ?? "―"],
    ["診療日 / Date of visit", statement.visitedOn],
    ["病名 / Diagnosis", statement.diseaseNames.join("、") || "―"],
  ];
  return (
    <>
      <h1 className="text-center text-xl font-bold">
        診療費明細書
        <span lang="en" className="block text-base">
          Statement of Medical Charges
        </span>
      </h1>
      <table className="w-full border-collapse text-sm">
        <tbody>
          {rows.map(([label, value]) => (
            <tr key={label}>
              <th scope="row" className="w-2/5 border border-neutral-400 px-3 py-1.5 text-left font-normal">
                {label}
              </th>
              <td className="border border-neutral-400 px-3 py-1.5">{value}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <table className="w-full border-collapse text-sm">
        <thead>
          <tr>
            <th className="border border-neutral-400 px-3 py-1.5 text-left">分類 / Category</th>
            <th className="border border-neutral-400 px-3 py-1.5 text-right">金額（円） / Amount (JPY)</th>
          </tr>
        </thead>
        <tbody>
          {statement.lines.map(({ section, sectionInEnglish, amount }) => (
            <tr key={section}>
              <td className="border border-neutral-400 px-3 py-1.5">
                {section} / <span lang="en">{sectionInEnglish}</span>
              </td>
              <td className="border border-neutral-400 px-3 py-1.5 text-right tabular-nums">
                {formatYen(Number(amount))}
              </td>
            </tr>
          ))}
          <tr className="font-bold">
            <td className="border border-neutral-400 px-3 py-1.5">合計 / Total</td>
            <td className="border border-neutral-400 px-3 py-1.5 text-right tabular-nums">
              {formatYen(Number(statement.totalAmount))}
            </td>
          </tr>
          <tr>
            <td className="border border-neutral-400 px-3 py-1.5">領収済み / Paid</td>
            <td className="border border-neutral-400 px-3 py-1.5 text-right tabular-nums">
              {formatYen(Number(statement.paidAmount))}
            </td>
          </tr>
        </tbody>
      </table>
      <p className="text-right text-sm">
        発行日 / Issued on {statement.issuedOn}
        <br />
        {statement.institutionName}
        <br />
        {[statement.institutionAddress, statement.institutionPhoneNumber].filter(Boolean).join("　")}
      </p>
    </>
  );
}

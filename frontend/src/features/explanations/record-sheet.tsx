"use client";

import { PrintRows } from "@/components/print-dialog";
import { langOf } from "@/features/languages/language";
import { usePatientFiles } from "@/features/files/patient-files";
import { fileUrl } from "@/lib/api";
import { formatDateTime, toLocal } from "@/lib/format";
import { useStaffName } from "@/lib/use-me";
import type { ExplanationRecord } from "./explanation";

/** 説明の記録を 1 枚で示す。空の項目も「記録なし」と書く（BR-467） */
export function RecordSheet({ view, patientName }: { view: ExplanationRecord; patientName: string }) {
  const staffName = useStaffName();
  const { record, formName, formVersion } = view;
  const files = usePatientFiles(record.patientId, { enabled: record.signatureFileId !== null }).data?.patientFiles;
  const signature = files?.find(({ id }) => id === record.signatureFileId);
  const orNone = (value: string | null) => value || "記録なし";

  return (
    <>
      <h1 className="text-center text-xl font-bold">説明の記録</h1>
      {record.status !== "確定" && <p className="text-center font-bold">（{record.status}）</p>}
      <PrintRows
        rows={[
          ["患者", patientName],
          ["説明した内容", `${formName}（第 ${formVersion} 版）`],
          ["説明した医師", staffName(record.explainedBy)],
          ["説明した相手", record.listener],
          ["使った言語", record.language],
          ["訳した人", [record.interpretation, record.interpreterName].filter(Boolean).join("　")],
          ...(record.interpretationReason
            ? ([["医療通訳を使わなかった理由", record.interpretationReason]] as [string, string][])
            : []),
          ["始めた日時", formatDateTime(toLocal(record.startedAt))],
          ["終えた日時", record.endedAt ? formatDateTime(toLocal(record.endedAt)) : "記録なし"],
          ["記録した時期", record.isLateEntry ? "後から記録" : "説明しながら記録"],
          ["理解の確認", orNone(record.understanding)],
          ["患者の決めたこと", orNone(record.decision)],
          ...(record.correctionReason ? ([["直した理由", record.correctionReason]] as [string, string][]) : []),
        ]}
      />
      <Words title="見せた日本語の文">{record.shownJapanese}</Words>
      {record.shownTranslation && (
        <Words title={`見せた${record.language}の文`} lang={langOf(record.language)}>
          {record.shownTranslation}
        </Words>
      )}
      <Words title="文書のほかに話したこと、訳した内容">{orNone(record.addedText)}</Words>
      <Words title="患者の答え">{orNone(record.patientWords)}</Words>
      {record.decisionReason && <Words title="理由と、伝えたほかの方法">{record.decisionReason}</Words>}
      <section className="break-inside-avoid">
        <h2 className="mb-1 font-bold">署名</h2>
        {signature ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={fileUrl(signature.storageKey)} alt="患者の署名" className="h-28 border border-neutral-400" />
        ) : (
          <p>記録なし</p>
        )}
        <p className="mt-2 text-xs">
          画面に書いた署名の画像で、電子署名の法律にもとづく署名ではない。日本語の文と訳した文の意味が違うときは、日本語の文を正とする。
        </p>
      </section>
    </>
  );
}

function Words({ title, lang, children }: { title: string; lang?: string; children: string }) {
  return (
    <section>
      <h2 className="mb-1 font-bold">{title}</h2>
      <p lang={lang} className="text-sm leading-relaxed whitespace-pre-wrap">
        {children}
      </p>
    </section>
  );
}

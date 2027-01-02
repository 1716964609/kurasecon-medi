"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { Loaded } from "@/components/loaded";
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
import { plain } from "@/features/orders/order-summary";
import { useCommentNames } from "@/features/settings/national-names";
import { graphql } from "@/gql";
import type { ReceiptPreviewQuery } from "@/gql/graphql";
import { formatDate, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { cn } from "@/lib/utils";
import { NoteDialog, type Note } from "./note-dialog";
import { ReceiptProblems } from "./receipt-problems";
import { PURPOSES, type ReceiptRow } from "./receipts";

const PREVIEW = graphql(`
  query ReceiptPreview($id: Long!, $patientId: Long!, $purpose: UkeFilePurpose!) {
    receiptPreview(id: $id, purpose: $purpose) {
      canBeClaimed
      problems {
        ...ReceiptProblemFields
      }
      outsidePrescriptions {
        orderId
        issuedOn
        rps {
          rp {
            id
          }
          items {
            name
          }
        }
      }
      content {
        patientName
        totalPoints
        dpcPoints
        burdenRate
        specialNotes
        institution {
          name
          institutionCode
        }
        patient {
          birthDate
          sex
        }
        insurance {
          insurerNumber
          symbol
          number
          relationship
        }
        subsidies {
          subsidy {
            id
            payerNumber
            recipientNumber
          }
          system {
            name
          }
        }
        diseases {
          disease {
            id
            displayName
            isMain
            startDate
            outcome
          }
        }
        lines {
          categoryCode
          points
          times
          items {
            code
            name
            quantity
            isComment
            isCombined
            commentValue
          }
        }
        meals {
          name
          count
          amount
        }
        remarks {
          id
          text
          commentMasterId
          insuranceCombinationId
          monthFrom
          monthTo
          scope
          orderId
          hospitalizationId
        }
        symptomDescriptions {
          id
          category
          text
          insuranceCombinationId
          monthFrom
          monthTo
          scope
        }
      }
    }
    receiptSpecialNotes(patientId: $patientId) {
      id
      code
      startDate
      endDate
    }
  }
`);

const REMOVE_REMARK = graphql(`
  mutation RemoveReceiptRemark($id: Long!) {
    removeReceiptRemark(id: $id)
  }
`);

const REMOVE_DESCRIPTIONS = graphql(`
  mutation RemoveSymptomDescriptions($id: Long!) {
    removeSymptomDescriptions(id: $id)
  }
`);

const REMOVE_SPECIAL_NOTE = graphql(`
  mutation RemoveSpecialNote($id: Long!) {
    removeSpecialNote(id: $id)
  }
`);

type Preview = ReceiptPreviewQuery["receiptPreview"];

/** D15 レセプトのプレビュー（UC-068） */
export function ReceiptPreview({ row, onClose }: { row: ReceiptRow; onClose: () => void }) {
  const act = useAction();
  const { receipt, patient, insuranceName } = row;
  const [purpose, setPurpose] = useState<(typeof PURPOSES)[number]>("請求用");
  const [note, setNote] = useState<Note | "新しい" | null>(null);
  const [removing, setRemoving] = useState<Note | null>(null);
  const query = useData(PREVIEW, { id: receipt.id, patientId: patient.id, purpose });
  const comments = useCommentNames(query.data?.receiptPreview.content.remarks.map((r) => r.commentMasterId) ?? []);

  const remove = ({ kind, id }: Note) =>
    kind === "摘要欄"
      ? act(REMOVE_REMARK, { id })
      : kind === "症状詳記"
        ? act(REMOVE_DESCRIPTIONS, { id })
        : act(REMOVE_SPECIAL_NOTE, { id });

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-3rem)] flex-col sm:max-w-5xl">
        <DialogHeader>
          <DialogTitle>レセプトのプレビュー</DialogTitle>
          <DialogDescription>
            {formatMonth(receipt.treatmentMonth)}診療分　{receipt.scope}　{row.payer}
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ receiptPreview: preview, receiptSpecialNotes }) => {
            const notes = notesOf(preview, receiptSpecialNotes, receipt, comments);
            return (
              <div className="grid min-h-0 grid-cols-[1fr_16rem] gap-5 overflow-y-auto">
                <Paper preview={preview} insuranceName={insuranceName} actualDays={receipt.actualDays} />
                <div className="flex flex-col gap-3">
                  <Chips label="用途" options={PURPOSES} value={purpose} onChange={setPurpose} />
                  {purpose === "点検用" && <Notice tone="info">点検用は、請求には使えません。</Notice>}
                  <ReceiptProblems problems={preview.problems} />
                  {preview.problems.length === 0 && <Notice tone="done">見つかった問題はありません。</Notice>}
                  <h3 className="mt-2 font-bold">書き足したこと</h3>
                  <ul className="divide-y rounded-lg bg-muted px-4 py-1">
                    {notes.map((item) => (
                      <li key={`${item.kind}-${item.id}`} className="flex items-center gap-1 py-2">
                        <span className="min-w-0 flex-1">
                          {item.kind}
                          <span className="block truncate text-xs text-muted-foreground">{item.summary}</span>
                        </span>
                        {item.isAutomatic ? (
                          <span className="text-xs text-muted-foreground">自動</span>
                        ) : (
                          <>
                            <Button variant="ghost" size="xs" onClick={() => setNote(item)}>
                              直す
                            </Button>
                            <Button
                              variant="ghost"
                              size="xs"
                              className="text-muted-foreground"
                              onClick={() => setRemoving(item)}
                            >
                              消す
                            </Button>
                          </>
                        )}
                      </li>
                    ))}
                    {notes.length === 0 && <li className="py-2 text-muted-foreground">まだありません。</li>}
                  </ul>
                  <Button variant="secondary" onClick={() => setNote("新しい")}>
                    書き足す
                  </Button>
                </div>
              </div>
            );
          }}
        </Loaded>
        <DialogFooter>
          <Button onClick={onClose}>閉じる</Button>
        </DialogFooter>
        {note && <NoteDialog row={row} note={note === "新しい" ? undefined : note} onClose={() => setNote(null)} />}
        <ConfirmDialog
          open={removing !== null}
          onOpenChange={(open) => !open && setRemoving(null)}
          title={`${removing?.kind}を消しますか`}
          description={
            removing?.kind === "症状詳記"
              ? "四つの項目をまとめて消します。元には戻せません。"
              : "この期間の、ほかの月のレセプトからも消えます。"
          }
          action="消す"
          onConfirm={() => remove(removing!)}
        />
      </DialogContent>
    </Dialog>
  );
}

/** 選択式のコメントの、コードと文面と値。レセプトには、文面と値がつながって届く */
function commentOf(
  { commentMasterId, text }: Pick<Preview["content"]["remarks"][number], "commentMasterId" | "text">,
  comments: ReturnType<typeof useCommentNames>,
) {
  const name = comments.nameOf(commentMasterId);
  return { code: comments.codeOf(commentMasterId), text: name, value: text.slice(name.length) };
}

/** このレセプトに載っている、職員が書き足したもの */
function notesOf(
  { content }: Preview,
  specialNotes: ReceiptPreviewQuery["receiptSpecialNotes"],
  { periodStart, periodEnd }: ReceiptRow["receipt"],
  comments: ReturnType<typeof useCommentNames>,
): Note[] {
  const [first] = content.symptomDescriptions;
  return [
    ...content.remarks.map((remark): Note => ({
      kind: "摘要欄",
      id: remark.id,
      summary: remark.text,
      isAutomatic: remark.orderId !== null || remark.hospitalizationId !== null,
      isThisInsuranceOnly: remark.insuranceCombinationId !== null,
      from: remark.monthFrom,
      to: remark.monthTo,
      texts: [remark.text],
      comment: remark.commentMasterId === null ? undefined : commentOf(remark, comments),
    })),
    ...(first
      ? [
          {
            kind: "症状詳記" as const,
            id: first.id,
            summary: first.text,
            isThisInsuranceOnly: first.insuranceCombinationId !== null,
            from: first.monthFrom,
            to: first.monthTo,
            texts: content.symptomDescriptions
              .toSorted((a, b) => a.category.localeCompare(b.category))
              .map(({ text }) => text),
          },
        ]
      : []),
    ...specialNotes
      .filter((note) => note.startDate <= periodEnd && (note.endDate ?? periodStart) >= periodStart)
      .map((note): Note => ({
        kind: "特記事項",
        id: note.id,
        summary: note.code,
        from: note.startDate,
        to: note.endDate,
        texts: [note.code],
      })),
  ];
}

function Paper({
  preview: { content, outsidePrescriptions },
  insuranceName,
  actualDays,
}: {
  preview: Preview;
  insuranceName: string;
  actualDays: number;
}) {
  const { patient, insurance, subsidies, diseases, lines, meals, remarks, symptomDescriptions } = content;
  return (
    <div className="flex flex-col gap-4 self-start bg-white p-6 text-black ring-1 ring-border">
      <div className="grid grid-cols-2 gap-3 border-b border-neutral-400 pb-3">
        <div>
          <p className="text-lg font-bold">{content.patientName}</p>
          <p>
            {patient.birthDate && `${formatDate(patient.birthDate)}生`}　{patient.sex}
          </p>
          <p className="mt-2 text-xs">
            {content.institution.name}　{content.institution.institutionCode}
          </p>
        </div>
        <dl className="grid grid-cols-[auto_1fr] gap-x-3 text-right">
          <dt className="text-left">保険</dt>
          <dd>
            {insuranceName}
            {content.burdenRate !== null && `　${content.burdenRate}割`}
          </dd>
          {insurance && (
            <>
              <dt className="text-left">保険者番号</dt>
              <dd>{insurance.insurerNumber}</dd>
              <dt className="text-left">記号・番号</dt>
              <dd>
                {insurance.symbol}・{insurance.number}（{insurance.relationship}）
              </dd>
            </>
          )}
          {subsidies.map(({ subsidy, system }) => (
            <div key={subsidy.id} className="contents">
              <dt className="text-left">{system.name}</dt>
              <dd>
                {subsidy.payerNumber}・{subsidy.recipientNumber}
              </dd>
            </div>
          ))}
          {content.specialNotes.length > 0 && (
            <>
              <dt className="text-left">特記事項</dt>
              <dd>{content.specialNotes.join("、")}</dd>
            </>
          )}
          <dt className="text-left">診療実日数</dt>
          <dd>{actualDays}日</dd>
          {content.dpcPoints > 0 && (
            <>
              <dt className="text-left">DPC の包括</dt>
              <dd>{formatNumber(content.dpcPoints)}点</dd>
            </>
          )}
          <dt className="text-left">合計</dt>
          <dd className="font-bold">{formatNumber(content.totalPoints)}点</dd>
        </dl>
      </div>
      <section>
        <h3 className="mb-1 font-bold">傷病名</h3>
        {diseases.map(({ disease }, index) => (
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
        {diseases.length === 0 && <p>傷病名がありません。</p>}
      </section>
      <section>
        <h3 className="mb-1 font-bold">摘要</h3>
        <table className="w-full">
          <tbody>
            {lines.map((line, index) => (
              <tr key={index}>
                <td className="w-10 align-top">{line.categoryCode}</td>
                <td>
                  {line.items.map((item, itemIndex) => (
                    <span key={itemIndex} className={cn("block", item.isCombined && "pl-4")}>
                      {item.name}
                      {item.isComment
                        ? item.commentValue
                        : Number(item.quantity) !== 1 && ` ×\u00a0${plain(item.quantity)}`}
                    </span>
                  ))}
                </td>
                <td className="w-28 text-right align-bottom">
                  {line.points !== 0 && `${formatNumber(line.points)} × ${line.times}`}
                </td>
              </tr>
            ))}
            {outsidePrescriptions.flatMap(({ orderId, issuedOn, rps }) =>
              rps.map(({ rp, items }) => (
                <tr key={`${orderId}-${rp.id}`}>
                  <td className="w-10 align-top">80</td>
                  <td>
                    {items.map(({ name }) => name).join("、")}（{formatShortDate(issuedOn)}{" "}
                    の院外処方。点検用だけに出ます）
                  </td>
                  <td className="w-28 text-right">―</td>
                </tr>
              )),
            )}
            {meals.map(({ name, count, amount }) => (
              <tr key={name}>
                <td className="w-10 align-top">97</td>
                <td>{name}</td>
                <td className="w-28 text-right">
                  {count}回　{formatYen(Number(amount))}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {remarks.map(({ id, text }) => (
          <p key={id} className="mt-2 whitespace-pre-wrap">
            〔摘要欄〕{text}
          </p>
        ))}
        {symptomDescriptions.map(({ id, category, text }) => (
          <p key={id} className="mt-2 whitespace-pre-wrap">
            〔症状詳記　{category}〕{text}
          </p>
        ))}
      </section>
    </div>
  );
}

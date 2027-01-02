"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { HINT_TONES } from "@/features/hints/hint";
import { HintDialog } from "@/features/hints/hint-dialog";
import { FINISH_INQUIRY } from "@/features/hints/inquiry";
import { AskAgainDialog, ReplyDialog } from "@/features/hints/inquiry-dialogs";
import { InquiryContent } from "@/features/hints/inquiry-content";
import { LabResultDialog } from "@/features/lab-results/result-dialog";
import { CONFIRM_CANCELLATION } from "@/features/orders/order-actions";
import { OrderCard } from "@/features/orders/order-card";
import { DecideDateDialog, useOrderHistory } from "@/features/orders/order-operation-dialogs";
import { describeRp, summarizeOrder } from "@/features/orders/order-summary";
import type { OrderView } from "@/features/orders/order-view";
import { AlertBadges } from "@/features/patient/alert-badges";
import { parseRecord } from "@/features/records/record-content";
import { RecordImages } from "@/features/records/record-images";
import { graphql } from "@/gql";
import { formatDateTime, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import { ACCEPT, DISCARD_CHANGE } from "./confirmations";
import type { RequestRow } from "./request-rows";

const REQUEST_CORRECTION = graphql(`
  mutation RequestOrderCorrection($id: Long!, $reason: String!) {
    requestOrderCorrection(id: $id, reason: $reason) {
      doctorName
    }
  }
`);

const REQUEST_REVISION = graphql(`
  mutation RequestOrderRevision($id: Long!, $reason: String!) {
    requestOrderRevision(orderId: $id, reason: $reason) {
      wardName
    }
  }
`);

const RECEIVE = graphql(`
  mutation ReceiveAtDepartment($orderId: Long!) {
    receiveAtDepartment(orderId: $orderId) {
      wardName
    }
  }
`);

const PERFORM = graphql(`
  mutation PerformAtDepartment($orderId: Long!) {
    performAtDepartment(orderId: $orderId) {
      wardName
    }
  }
`);

const CANCEL_RECEPTION = graphql(`
  mutation CancelDepartmentReception($orderId: Long!, $reason: String) {
    cancelDepartmentReception(orderId: $orderId, reason: $reason) {
      wardName
    }
  }
`);

/** 患者の画面のうち、依頼の元があるところ */
const SOURCE = {
  オーダー: { tab: "orders", label: "オーダー" },
  部門: { tab: "orders", label: "オーダー" },
  投与: { tab: "orders", label: "オーダー" },
  診療録: { tab: "records", label: "診療録" },
  傷病名: { tab: "diseases", label: "傷病名" },
  診断書: { tab: "accidents", label: "交通事故" },
  手がかり: { tab: "records", label: "診療録" },
  医師への確認: { tab: "records", label: "診療録" },
} as const;

/** 選んだ依頼の内容と、その依頼にできる操作 */
export function RequestPanel({
  row,
  isDoctor,
  isPrinted,
  isSending,
  today,
  submit,
  onProcess,
  onPrint,
  onOpenSource,
}: {
  row: RequestRow;
  isDoctor: boolean;
  /** 使える注射ラベルを、もう印刷したか */
  isPrinted: boolean;
  isSending: boolean;
  today: string;
  /** 送信して、断られた理由を一覧の上に出す */
  submit: (action: () => unknown) => void;
  onProcess: () => void;
  onPrint: () => void;
  /** 元のある画面を開く。省くと、パソコンの患者の画面を開く */
  onOpenSource?: () => void;
}) {
  const act = useAction();
  const router = useRouter();
  const [dialog, setDialog] = useState<
    "修正" | "結果" | "日付" | "実施の取消" | "手がかり" | "答える" | "聞き直す" | null
  >(null);
  const close = () => setDialog(null);
  const { patient, view } = row;
  const order = row.type === "オーダー" ? row.request.request : row.type === "部門" ? row.order.order : undefined;
  const reception = row.type === "部門" ? row.order.reception : null;
  const canReceive = order?.order.status === "有効";
  const orderId = order?.order.id ?? 0;
  const source = SOURCE[row.type];

  return (
    <>
      <div className="flex flex-col gap-1.5 px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　{[row.place, row.roomName].filter(Boolean).join(" ")}
        </p>
        <span className="flex flex-wrap gap-1 empty:hidden">
          <AlertBadges patientId={patient.id} alerts={row.alerts} />
        </span>
      </div>
      <RequestContent row={row} />
      {isPrinted && <Notice tone="info">このラベルは、もう印刷しました。</Notice>}

      {view === "承認待ち" && !isDoctor && <Notice tone="info">担当医の承認を待っています。</Notice>}
      {view === "受諾待ち" && isDoctor && <Notice tone="info">実施する職員の受諾を待っています。</Notice>}
      {((view === "承認待ち" && isDoctor) || (view === "受諾待ち" && !isDoctor)) && (
        <Button size="lg" disabled={isSending} onClick={onProcess}>
          {view === "受諾待ち" ? "受諾する" : row.status === "取消未承認" ? "取消を承認する" : "承認する"}
        </Button>
      )}

      {/* 受諾の前に「検査と照射」を開いた職員が、画面を移らずに続けられるようにする */}
      {view === "検査と照射" && row.status === "未受諾" && !isDoctor && (
        <Button size="lg" disabled={isSending} onClick={() => submit(() => act(ACCEPT, { ids: [orderId] }))}>
          受諾する
        </Button>
      )}

      {row.type === "手がかり" && (
        <Button size="lg" onClick={() => setDialog("手がかり")}>
          根拠を見て答える
        </Button>
      )}
      {row.type === "医師への確認" && isDoctor && (
        <Button size="lg" onClick={() => setDialog("答える")}>
          答える
        </Button>
      )}

      <ActionGroup>
        {row.type === "医師への確認" && !isDoctor && (
          <>
            <ActionItem
              disabled={isSending}
              onClick={() => submit(() => act(FINISH_INQUIRY, { id: row.inquiry.inquiry.id }))}
            >
              会計を直したので、完了にする
            </ActionItem>
            <ActionItem onClick={() => setDialog("聞き直す")}>もう一度聞く</ActionItem>
          </>
        )}
        {(row.type === "診療録" || row.type === "傷病名") && isDoctor && (
          <ActionItem
            disabled={isSending}
            onClick={() => submit(() => act(DISCARD_CHANGE, { id: row.confirmation.id }))}
          >
            変更を破棄する
          </ActionItem>
        )}
        {row.status === "未承認" && row.type === "オーダー" && isDoctor && (
          <ActionItem onClick={() => setDialog("修正")}>職員に修正を頼む</ActionItem>
        )}
        {view === "日付未定" && isDoctor && <ActionItem onClick={() => setDialog("日付")}>日付を決める</ActionItem>}
        {row.type === "部門" && (
          <>
            <ActionItem
              disabled={!canReceive || !!reception || isSending}
              onClick={() => submit(() => act(RECEIVE, { orderId }))}
            >
              受け付ける
            </ActionItem>
            <ActionItem
              disabled={reception?.status !== "受付済" || isSending}
              onClick={() => submit(() => act(PERFORM, { orderId }))}
            >
              実施を記録
            </ActionItem>
            {/* 実施した後の取消には、理由が要る（BR-129） */}
            <ActionItem
              disabled={!reception || isSending}
              onClick={() =>
                reception?.status === "実施済"
                  ? setDialog("実施の取消")
                  : submit(() => act(CANCEL_RECEPTION, { orderId }))
              }
            >
              {reception?.status === "実施済" ? "実施を取り消す" : "受付を取り消す"}
            </ActionItem>
            {row.kind === "検体検査" && canReceive && (
              <ActionItem onClick={() => setDialog("結果")}>検査の結果</ActionItem>
            )}
            <ActionItem disabled={!canReceive} onClick={() => setDialog("修正")}>
              医師に修正を頼む
            </ActionItem>
          </>
        )}
        {row.type === "投与" && (
          <ActionItem disabled={isSending} onClick={onPrint}>
            ラベルを印刷
          </ActionItem>
        )}
        {view === "取消の確認" && (
          <ActionItem
            disabled={isDoctor || isSending}
            onClick={() => submit(() => act(CONFIRM_CANCELLATION, { id: orderId }))}
          >
            取消を確認
          </ActionItem>
        )}
        <ActionItem
          onClick={
            onOpenSource ??
            (() =>
              router.push(
                `/patients/${patient.id}/${source.tab}${row.type === "診断書" ? `?accident=${row.accidentId}` : ""}`,
              ))
          }
        >
          {onOpenSource ? "患者" : source.label}を開く
        </ActionItem>
      </ActionGroup>

      {dialog === "修正" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title={row.type === "部門" ? "医師に修正を頼む" : "職員に修正を頼む"}
          description={`${patient.name}　${row.text}`}
          fields={[{ name: "reason", label: "直してほしい内容", required: true, maxLength: 200 }]}
          action="頼む"
          onSave={async ({ reason }) => {
            const variables = { id: orderId, reason };
            await (row.type === "部門" ? act(REQUEST_REVISION, variables) : act(REQUEST_CORRECTION, variables));
            close();
          }}
        />
      )}
      {dialog === "実施の取消" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="実施を取り消す"
          description={`${patient.name}　${row.text}`}
          fields={[{ name: "reason", label: "理由", required: true, maxLength: 200 }]}
          action="取り消す"
          onSave={async ({ reason }) => {
            await act(CANCEL_RECEPTION, { orderId, reason });
            close();
          }}
        />
      )}
      {dialog === "手がかり" && row.type === "手がかり" && <HintDialog view={row.hint} canReassign onClose={close} />}
      {dialog === "答える" && row.type === "医師への確認" && <ReplyDialog view={row.inquiry} onClose={close} />}
      {dialog === "聞き直す" && row.type === "医師への確認" && <AskAgainDialog view={row.inquiry} onClose={close} />}
      {dialog === "結果" && order && <LabResultDialog order={order.order} onClose={close} />}
      {dialog === "日付" && order && <DecideDateDialog view={order} today={today} onClose={close} />}
    </>
  );
}

function RequestContent({ row }: { row: RequestRow }) {
  switch (row.type) {
    case "オーダー":
      return (
        <>
          <OrderPreview view={row.request.request} />
          {row.request.previous && (
            <Notice tone="info" title="変更前">
              {summarizeOrder(row.request.previous)}
            </Notice>
          )}
          {row.request.changes && (
            <Notice tone="info" title="変更した内容">
              <span className="whitespace-pre-line">{row.request.changes}</span>
            </Notice>
          )}
        </>
      );
    case "部門": {
      const { reception, receivedByName, performedByName } = row.order;
      return (
        <>
          <OrderPreview view={row.order.order} />
          {reception && (
            <p className="px-1 text-xs text-muted-foreground">
              受付 {formatDateTime(toLocal(reception.receivedAt))}　{receivedByName}
              {reception.performedAt && (
                <span className="block">
                  実施 {formatDateTime(toLocal(reception.performedAt))}　{performedByName}
                </span>
              )}
            </p>
          )}
        </>
      );
    }
    case "投与":
      return (
        <div className="rounded-lg bg-background px-3.5 py-2.5">
          <p className="font-bold">{row.date}</p>
          <p>{row.text}</p>
          <p className="text-xs text-muted-foreground">{describeRp(row.task.rp!)}</p>
        </div>
      );
    case "診療録": {
      const { text, fileIds } = parseRecord(row.content);
      const { previousContent, requestedByName } = row.confirmation;
      return (
        <>
          <p className="rounded-lg bg-paper px-3 py-2 whitespace-pre-wrap">{text}</p>
          <RecordImages patientId={row.patient.id} fileIds={fileIds} />
          <p className="px-1 text-xs whitespace-pre-wrap text-muted-foreground">
            {requestedByName} さんが代わりに、{row.date}。変更前：
            {previousContent ? parseRecord(previousContent).text : "なし"}
          </p>
        </>
      );
    }
    case "診断書":
      return (
        <>
          <div className="rounded-lg bg-background px-3.5 py-2.5">
            <p className="font-bold">{row.text}</p>
            <p className="text-xs text-muted-foreground">{row.date}</p>
            <p className="mt-1 whitespace-pre-wrap">{row.course || "経過は、まだ書いていません。"}</p>
          </div>
          <Notice tone="info">交通事故の画面で「続き」を開き、直してから確定してください。</Notice>
        </>
      );
    case "手がかり":
      return (
        <Notice tone={HINT_TONES[row.hint.hint.severity]} title={row.hint.itemName ?? row.hint.hint.kind}>
          {row.hint.hint.message}
        </Notice>
      );
    case "医師への確認":
      return <InquiryContent view={row.inquiry} />;
    case "傷病名":
      return (
        <div className="rounded-lg bg-background px-3.5 py-2.5">
          <p className="font-bold">{row.text}</p>
          <p className="mt-1 text-xs text-muted-foreground">
            {row.confirmation.requestedByName} さんが、{row.date ?? "入力"}
          </p>
        </div>
      );
  }
}

/** オーダーの内容と、最後に添えられた理由（修正の依頼、取消の理由など） */
function OrderPreview({ view }: { view: OrderView }) {
  const history = useOrderHistory(view.order.id).data?.orderHistory;
  const last = history?.findLast(({ reason }) => reason);
  return (
    <>
      <div className="[&_section]:bg-background">
        <OrderCard view={view} showsPeriod />
      </div>
      <p className="px-1 text-xs text-muted-foreground">
        {view.createdByName}が入力　担当医 {view.doctorName}
        {last && (
          <span className="block">
            {last.changedBy}：{last.reason}
          </span>
        )}
      </p>
    </>
  );
}

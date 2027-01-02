"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useId, useRef, useState } from "react";
import { ChartPaper } from "@/components/chart-paper";
import { Chips } from "@/components/chips";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientBand } from "@/components/layout/patient-band";
import { usePatientBand } from "@/components/layout/patient-layout";
import { WorkLayout } from "@/components/layout/work-layout";
import { Loaded } from "@/components/loaded";
import { NotFoundMessage } from "@/components/not-found-message";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Landing, useLanded } from "@/components/landing";
import { InPane } from "@/components/side-pane";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { MoreMenu } from "@/components/ui/menu";
import { Textarea } from "@/components/ui/textarea";
import { useDiseases, type DiseaseView } from "@/features/diseases/disease";
import { DiseaseDialog } from "@/features/diseases/disease-dialog";
import { IssueDialog, issueLabel } from "@/features/orders/issue-dialog";
import { ORDER_ICONS } from "@/features/orders/order-icons";
import { OrderCard } from "@/features/orders/order-card";
import { OrderDialog, type OrderTarget } from "@/features/orders/order-dialog";
import { summarizeOrder } from "@/features/orders/order-summary";
import type { OrderView } from "@/features/orders/order-view";
import { CancelOrderDialog } from "@/features/orders/order-operation-dialogs";
import { needsPregnancyAnswer, useOtcCheck, type OtcCheck } from "@/features/orders/otc-similar";
import { PregnancyCheck } from "@/features/orders/pregnancy-check";
import { useSessionOrders } from "@/features/orders/session-orders";
import { SetDialog } from "@/features/orders/set-dialog";
import { ExplainDialog } from "@/features/explanations/explain-dialog";
import { ForeignMedicineNote } from "@/features/foreign-medicines/foreign-medicine-note";
import { SessionHints } from "@/features/hints/session-hints";
import { AlertBadges } from "@/features/patient/alert-badges";
import { useEncounters } from "@/features/patient/encounters";
import { RecordImages } from "@/features/records/record-images";
import { RecordingDialog } from "@/features/records/recording-dialog";
import { RevisionsDialog } from "@/features/records/revisions-dialog";
import { APPROVE_ALL, DISCARD_CHANGE } from "@/features/requests/confirmations";
import { graphql } from "@/gql";
import type { OutpatientRecordQuery } from "@/gql/graphql";
import { formatDateTime, formatShortDate, formatTime, toLocal } from "@/lib/format";
import { useVisitPurposes } from "@/lib/masters";
import { useAction } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { useNow } from "@/lib/use-now";
import { HeldItem, useHold } from "@/lib/use-hold";
import { useShortcuts } from "@/lib/use-shortcuts";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { PastRecords } from "./past-records";
import { SchemaDialog } from "./schema-dialog";
import { LastPlan, Trends } from "./since-last";
import { TemplateDialog } from "./template-dialog";
import { useOpenConfirmations, useRecordEditor, useRecordQuery } from "./use-outpatient-record";

const FINISH = graphql(`
  mutation FinishConsultation($sessionId: Long!) {
    finishConsultation(sessionId: $sessionId) {
      isEditable
    }
  }
`);

/** S04 診察（UC-027、UC-029、UC-034、UC-035、UC-046） */
export function ConsultationScreen({ params }: { params: Promise<{ sessionId: string }> }) {
  const { sessionId } = use(params);
  const now = useNow();
  return now && <SessionLoader sessionId={Number(sessionId)} now={now} />;
}

function SessionLoader({ sessionId, now }: { sessionId: number; now: string }) {
  const query = useRecordQuery(sessionId);
  if (query.error?.code === "NOT_FOUND" || Number.isNaN(sessionId)) {
    return (
      <NotFoundMessage
        message="この受付は見つかりません。取り消された可能性があります。"
        href="/reception"
        back="外来受付に戻る"
      />
    );
  }
  return (
    <Loaded query={query}>
      {({ outpatientRecord }) => <Consultation key={sessionId} view={outpatientRecord} now={now} />}
    </Loaded>
  );
}

/** 外来で出せるオーダー。数字は、追加を開くキー */
const ORDER_KINDS = ["処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "会計依頼"] as const;
const DESTINATIONS = ["入院のオーダー", "外来のオーダー"] as const;

/** つかんだオーダーを置ける場所の名前 */
const TODAY = "today";

type Dialog = "傷病名" | "セット" | "テンプレート" | "録音" | "シェーマ" | "変更履歴" | "説明";

function Consultation({ view, now }: { view: OutpatientRecordQuery["outpatientRecord"]; now: string }) {
  const { session, record, pastRecords, editorName, aiConfirmedBy } = view;
  const { patientId, doctorId } = session;
  const today = now.slice(0, 10);
  const startedAt = toLocal(session.scheduledAt);
  const on = startedAt.slice(0, 10);
  // 過去の受付も、同じ画面で開く（UC-027 の A6）
  const day = on === today ? "今日" : "この日";

  const router = useRouter();
  const act = useAction();
  const noteId = useId();
  const photoInput = useRef<HTMLInputElement>(null);
  const editor = useRecordEditor(view);
  const { canEdit, isDoctor, isOpening } = editor;
  const images = useSubmit();
  const approval = useSubmit();
  const finishing = useSubmit();

  const band = usePatientBand(patientId, today).data;
  const purposes = useVisitPurposes(on);
  const staffName = useStaffName();
  const loadedOrders = useSessionOrders(session.id, { pollSeconds: 30 }).data?.orders;
  const orders = loadedOrders ?? [];
  const landed = useLanded(loadedOrders?.map(({ order }) => order.id));
  const loadedDiseases = useDiseases(patientId).data?.patientDiseases;
  const diseases = loadedDiseases ?? [];
  const landedDiseases = useLanded(loadedDiseases?.map(({ disease }) => disease.id));
  const confirmations = useOpenConfirmations(patientId);
  const stay = useEncounters(patientId, today)?.activeStay?.hospitalization;

  const [orderTarget, setOrderTarget] = useState<OrderTarget | null>(null);
  const [cancelling, setCancelling] = useState<OrderView | null>(null);
  const [issuing, setIssuing] = useState<OrderView | null>(null);
  const [editingDisease, setEditingDisease] = useState<DiseaseView | null>(null);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  // 入院中の患者には、入院のオーダーを出す（UC-034 の A7）
  const [destination, setDestination] = useState<(typeof DESTINATIONS)[number]>("入院のオーダー");
  const toStay = stay && destination === "入院のオーダー";
  const closeDialog = () => setDialog(null);

  const check = useOtcCheck({
    patientId,
    medicineIds: orders.flatMap(({ content }) =>
      content.__typename === "Prescription"
        ? content.rps.flatMap((rp) => rp.items.map(({ item }) => item.facilityMedicineId))
        : [],
    ),
    isInpatient: false,
    on,
  });
  const unjudged = countUnjudged(orders, check);

  const recordRequest = confirmations.find((request) => request.clinicalDocumentId === record?.id);
  const diseaseRequests = confirmations.filter((request) => request.patientDiseaseId !== null);
  const pendingOrders = orders.filter(({ order }) => order.status === "未承認" || order.status === "取消未承認");
  const isSent = session.status === "会計待" || session.status === "会計済";
  const pending = [
    recordRequest && "診療録",
    diseaseRequests.length > 0 && `傷病名 ${diseaseRequests.length} 件`,
    pendingOrders.length > 0 && `オーダー ${pendingOrders.length} 件`,
  ].filter(Boolean);

  // 編集ロックは診療録だけのもので、オーダーと傷病名はいつでも出せる（BR-057）
  /** 横の紙で入力しているもの。終えるまで、ほかの入力と「終えて送信」は止める */
  const entering =
    orderTarget?.kind ??
    (editingDisease ? "傷病名" : dialog && ["傷病名", "セット", "テンプレート"].includes(dialog) ? dialog : undefined);
  const entry = (name: string) => ({
    "aria-pressed": entering === name,
    disabled: entering !== undefined && entering !== name,
    title: entering && entering !== name ? `「${entering}」の入力を終えると押せます` : undefined,
  });

  // 前のオーダーを今日の頁に置いたら、中身を写した伝票を開く。直して保存するまで、何も変わらない
  const { held, holdable } = useHold<OrderView>({
    canDrop: (_, target) => target === TODAY && entering === undefined,
    onDrop: (view) => setOrderTarget({ kind: view.order.kind, copyOf: view }),
  });

  useShortcuts(
    entering
      ? {}
      : {
          ...Object.fromEntries(ORDER_KINDS.map((kind, index) => [index + 1, () => setOrderTarget({ kind })])),
          S: () => setDialog("セット"),
          D: () => setDialog("傷病名"),
          E: () => setDialog("説明"),
          ...(canEdit && {
            T: () => setDialog("テンプレート"),
            R: () => setDialog("録音"),
            I: () => photoInput.current?.click(),
            G: () => setDialog("シェーマ"),
          }),
        },
  );

  async function finish() {
    await editor.flush();
    await act(FINISH, { sessionId: session.id });
    router.push(`/reception?selected=${session.id}`);
  }

  return (
    <WorkLayout
      band={band && <PatientBand data={band} currentTab="外来" />}
      identity={
        band && (
          <>
            <span className="text-lg font-bold">{band.patient.patient.name}</span>
            <span className="text-xs text-muted-foreground">
              {band.patient.patient.patientNumber}　{band.patient.age ?? "年齢不明"}　{band.patient.patient.sex}
            </span>
            <AlertBadges patientId={patientId} alerts={band.patient.alerts} />
          </>
        )
      }
      past={
        <>
          <Trends patientId={patientId} on={on} />
          <div className="mt-4 flex flex-col gap-2 pr-7 empty:hidden">
            <ForeignMedicineNote patientId={patientId} />
          </div>
          <PastRecords
            sessionId={session.id}
            recent={pastRecords}
            copyTo={{
              sessionId: session.id,
              day,
              doctorId: isDoctor ? null : doctorId,
              canQuote: canEdit,
              beforeQuote: editor.flush,
              holdable,
            }}
          />
        </>
      }
      panelLabel="操作"
      panel={
        <>
          <h2 className="pl-1 text-[0.8125rem] font-bold">オーダーを追加</h2>
          <ActionGroup>
            {ORDER_KINDS.map((kind, index) => (
              <ActionItem
                key={kind}
                icon={ORDER_ICONS[kind]}
                shortcut={String(index + 1)}
                {...entry(kind)}
                onClick={() => setOrderTarget({ kind })}
              >
                {kind}
              </ActionItem>
            ))}
          </ActionGroup>
          <ActionGroup>
            <ActionItem shortcut="S" {...entry("セット")} onClick={() => setDialog("セット")}>
              セットから入れる
            </ActionItem>
          </ActionGroup>
          <h2 className="pt-3 pl-1 text-[0.8125rem] font-bold">書き加える</h2>
          <ActionGroup>
            <ActionItem shortcut="D" {...entry("傷病名")} onClick={() => setDialog("傷病名")}>
              傷病名
            </ActionItem>
            <ActionItem
              shortcut="T"
              {...entry("テンプレート")}
              disabled={!canEdit || entry("テンプレート").disabled}
              onClick={() => setDialog("テンプレート")}
            >
              テンプレート
            </ActionItem>
            <ActionItem shortcut="R" disabled={!canEdit} onClick={() => setDialog("録音")}>
              録音して下書き
            </ActionItem>
            <ActionItem shortcut="I" disabled={!canEdit} onClick={() => photoInput.current?.click()}>
              写真を貼る
            </ActionItem>
            <ActionItem shortcut="G" disabled={!canEdit} onClick={() => setDialog("シェーマ")}>
              シェーマを描く
            </ActionItem>
          </ActionGroup>
          <ActionGroup>
            <ActionItem shortcut="E" onClick={() => setDialog("説明")}>
              説明する
            </ActionItem>
          </ActionGroup>
          <div className="mt-auto flex flex-col gap-2.5 pt-6">
            {session.status === "診察中" && (
              <SessionHints
                sessionId={session.id}
                content={savedContentOf(record, orders, diseases)}
                isBlank={!record && orders.length === 0}
              />
            )}
          </div>
          <div className="sticky -bottom-6 -mx-4 -mb-6 flex flex-col gap-2.5 bg-panel px-4 pt-3 pb-6">
            {unjudged > 0 && <p className="px-1 text-xs text-pending">特別の料金 {unjudged} 件が未選択</p>}
            <Refusal reasons={finishing.reasons} />
            {isDoctor && session.status === "診察中" && (canEdit || isOpening) ? (
              <Button
                size="lg"
                disabled={!canEdit || unjudged > 0 || finishing.isSending || entering !== undefined}
                title={entering && `「${entering}」の入力を終えると押せます`}
                onClick={() => finishing.submit(finish)}
              >
                終えて送信
              </Button>
            ) : canEdit ? (
              <Button variant="secondary" onClick={editor.stop}>
                編集を終える
              </Button>
            ) : (
              !isOpening && (
                <>
                  {isSent && (
                    <p className="px-1 text-xs text-muted-foreground">送信済みです。直すと、会計にも伝わります。</p>
                  )}
                  {!editor.isLockedByOther && (
                    <Button variant="secondary" onClick={editor.start}>
                      {isDoctor ? "診療録を直す" : "代わりに入力する"}
                    </Button>
                  )}
                  <Link
                    href={`/reception?selected=${session.id}`}
                    className={buttonVariants({ variant: "outline", className: "border-transparent" })}
                  >
                    外来受付に戻る
                  </Link>
                </>
              )
            )}
          </div>
        </>
      }
    >
      <div className="flex flex-wrap items-baseline gap-x-3">
        <h2 className="font-heading text-[1.375rem] font-semibold">{day}の診療録</h2>
        <span className="font-medium">{formatDateTime(startedAt)}</span>
        <span className="ml-auto text-xs text-muted-foreground">
          {purposes.find(({ value }) => value === String(session.visitPurposeId))?.label}　医師 {staffName(doctorId)}
        </span>
      </div>

      {session.patientMemo && (
        <p className="-mt-2 rounded-lg bg-info-soft px-3.5 py-2 text-info">受付から：{session.patientMemo}</p>
      )}
      {editor.isLockedByOther && (
        <Notice tone="pending" title={`${editorName} さんが編集しています`}>
          終わるまでは、診療録を直せません。オーダーと傷病名は入れられます。
        </Notice>
      )}
      {canEdit && !isDoctor && (
        <Notice tone="info" title="医師の代わりに入力しています">
          入力した内容は「未承認」になり、{staffName(doctorId)}（医師）の確認を待ちます。
        </Notice>
      )}
      {pending.length > 0 && (
        <Notice tone="pending" title={`未承認の代行入力：${pending.join("、")}`}>
          {isDoctor ? (
            <span className="mt-1 flex gap-2">
              <Button
                size="sm"
                disabled={approval.isSending}
                onClick={() =>
                  approval.submit(async () => {
                    await act(APPROVE_ALL, {
                      orderIds: pendingOrders.map(({ order }) => order.id),
                      confirmationRequestIds: [...(recordRequest ? [recordRequest] : []), ...diseaseRequests].map(
                        ({ id }) => id,
                      ),
                    });
                    finishing.clear();
                  })
                }
              >
                まとめて承認する
              </Button>
              {recordRequest && (
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={approval.isSending}
                  onClick={() =>
                    approval.submit(async () => {
                      await act(DISCARD_CHANGE, { id: recordRequest.id });
                      finishing.clear();
                    })
                  }
                >
                  診療録の変更を破棄する
                </Button>
              )}
            </span>
          ) : (
            "医師が承認するまで、診察を終えられません。"
          )}
        </Notice>
      )}
      <Refusal reasons={approval.reasons} />
      {stay && (
        <Notice tone="pending" title="この患者は入院中です">
          <div className="flex flex-col gap-2">
            これから出すオーダーを選んでください。入院のオーダーは、「オーダー」のタブで見られます。
            <Chips label="オーダーを出す先" options={DESTINATIONS} value={destination} onChange={setDestination} />
          </div>
        </Notice>
      )}

      <LastPlan patientId={patientId} on={on} last={pastRecords[0]} />

      <section aria-label="傷病名" className="flex rounded-sm border border-rule">
        <h3 className="flex flex-none items-center border-r border-rule bg-muted px-3 text-xs text-muted-foreground">
          傷病名
        </h3>
        <div className="min-w-0 flex-1 px-3">
          {diseases.length === 0 && <p className="py-2 text-muted-foreground">まだありません。</p>}
          <ul className="divide-y divide-border">
            {diseases.map((item) => (
              <li
                key={item.disease.id}
                className={cn("flex items-center gap-3 py-2", landedDiseases.includes(item.disease.id) && "landed")}
              >
                <span className={item.disease.isMain ? "font-bold" : undefined}>{item.disease.displayName}</span>
                {item.disease.isMain && <Badge variant="secondary">主病</Badge>}
                {item.disease.status === "未承認" && <Badge variant="pending">未承認</Badge>}
                <span className="ml-auto text-xs text-muted-foreground">
                  {item.master.icd10Code}　{formatShortDate(item.disease.startDate)} から
                  {item.disease.outcome && `　${item.disease.outcome} ${formatShortDate(item.disease.endDate!)}`}
                </span>
                <Button
                  variant="ghost"
                  size="xs"
                  className="text-info hover:text-info"
                  aria-label={`${item.disease.displayName}を直す`}
                  onClick={() => setEditingDisease(item)}
                >
                  直す
                </Button>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <ChartPaper
        isToday
        drop={{ target: TODAY, isReady: held !== null, isOver: held?.over === TODAY }}
        notes={
          <div className="flex flex-col gap-2">
            <Label htmlFor={noteId} className="sr-only">
              本文
            </Label>
            <Textarea
              id={noteId}
              className="ruled field-sizing-content min-h-56 resize-none leading-7 rounded-none border-0 bg-background px-3 py-0 focus-visible:ring-inset disabled:bg-background disabled:opacity-100"
              disabled={!canEdit}
              value={editor.text}
              onChange={(event) => editor.write(event.target.value)}
              onBlur={editor.saveNow}
            />
            <div className="flex flex-col gap-2 px-3 pb-3 empty:hidden">
              <p className="flex min-h-6 items-center text-xs text-muted-foreground">
                <span role="status">
                  {editor.isUnsaved ? "保存していない文章があります" : record && canEdit ? "保存しました" : ""}
                </span>
                {record && (
                  <Button variant="ghost" size="xs" className="ml-auto" onClick={() => setDialog("変更履歴")}>
                    変更履歴
                  </Button>
                )}
              </p>
              {aiConfirmedBy && (
                <p className="text-xs text-muted-foreground">
                  AI の下書きから作った部分を、{aiConfirmedBy} さんが確かめました。
                </p>
              )}
              <Refusal reasons={editor.error?.reasons ?? images.reasons} />
              <RecordImages
                patientId={patientId}
                fileIds={editor.fileIds}
                onRemove={canEdit ? (id) => images.submit(() => editor.removeImage(id)) : undefined}
              />
              <input
                ref={photoInput}
                type="file"
                hidden
                multiple
                accept="image/*"
                aria-label="写真を選ぶ"
                onChange={(event) => {
                  const files = [...(event.target.files ?? [])];
                  event.target.value = "";
                  images.submit(() =>
                    editor.addImages(files.map((file) => ({ file, title: file.name.replace(/\.[^.]+$/, "") }))),
                  );
                }}
              />
              {images.isSending && <p role="status">画像を保存しています。</p>}
            </div>
          </div>
        }
        orders={
          <>
            {orders.length === 0 && (
              <p className="px-3 py-4 text-muted-foreground">まだありません。右の紙から足せます。</p>
            )}
            {check && needsPregnancyAnswer(check) && (
              <div className="p-3">
                <PregnancyCheck patientId={patientId} check={check} />
              </div>
            )}
            {orders.map((item) => (
              <Landing key={item.order.id} isNew={landed.includes(item.order.id)}>
                <OrderCard
                  view={item}
                  check={isDoctor ? check : undefined}
                  actions={
                    <OrderActions view={item} onIssue={setIssuing} onEdit={setOrderTarget} onCancel={setCancelling} />
                  }
                />
              </Landing>
            ))}
          </>
        }
      />

      <InPane>
        {(dialog === "傷病名" || editingDisease) && (
          <DiseaseDialog
            patientId={patientId}
            record={editingDisease ?? undefined}
            today={today}
            isInpatient={false}
            doctorId={doctorId}
            onClose={() => {
              closeDialog();
              setEditingDisease(null);
            }}
          />
        )}
        {orderTarget && (
          <OrderDialog
            target={orderTarget}
            patientId={patientId}
            encounter={toStay && !orderTarget.previous ? { hospitalizationId: stay.id } : { sessionId: session.id }}
            doctorId={doctorId}
            now={`${on}T${formatTime(now).padStart(5, "0")}`}
            onClose={() => setOrderTarget(null)}
          />
        )}
        {dialog === "セット" && (
          <SetDialog
            kinds={toStay ? ["入院オーダー", "会計依頼"] : ["外来診療録", "会計依頼"]}
            patientId={patientId}
            encounter={toStay ? { hospitalizationId: stay.id } : { sessionId: session.id }}
            doctorId={isDoctor ? null : doctorId}
            today={on}
            beforeApply={editor.flush}
            onClose={closeDialog}
          />
        )}
        {dialog === "テンプレート" && (
          <TemplateDialog sessionId={session.id} beforeInsert={editor.flush} onClose={closeDialog} />
        )}
      </InPane>
      <HeldItem held={held}>
        <span className="flex h-10 items-center rounded-md border-2 border-stone/60 bg-background px-4 font-bold shadow-2xl">
          {held?.item.order.kind}　{held && summarizeOrder(held.item).slice(0, 24)}
        </span>
      </HeldItem>
      {dialog === "録音" && (
        <RecordingDialog
          patientId={patientId}
          kinds={["診察SOAP", "IC"]}
          target={{ sessionId: session.id }}
          beforeConfirm={editor.flush}
          onClose={closeDialog}
        />
      )}
      {dialog === "変更履歴" && record && <RevisionsDialog documentId={record.id} onClose={closeDialog} />}
      <SchemaDialog
        open={dialog === "シェーマ"}
        onClose={closeDialog}
        onSave={async ({ title, url }) => {
          const blob = await (await fetch(url)).blob();
          await editor.addImages([{ file: new File([blob], "schema.png", { type: blob.type }), title }]);
          closeDialog();
        }}
      />
      {dialog === "説明" && band && (
        <ExplainDialog
          patientId={patientId}
          patientName={band.patient.patient.name}
          encounter={{ sessionId: session.id }}
          onClose={closeDialog}
        />
      )}
      {cancelling && <CancelOrderDialog view={cancelling} onClose={() => setCancelling(null)} />}
      {issuing && band && (
        <IssueDialog
          view={issuing}
          patientNumber={band.patient.patient.patientNumber}
          today={today}
          onClose={() => setIssuing(null)}
        />
      )}
    </WorkLayout>
  );
}

/** 保存してある診療録、オーダー、傷病名を表す文字列。変わったら、手がかりを調べ直す */
const savedContentOf = (record: { content: string } | null, orders: OrderView[], diseases: DiseaseView[]) =>
  JSON.stringify([
    record?.content,
    orders.map(({ order, content }) => [order.id, order.status, content]),
    diseases.map(({ disease }) => [disease.id, disease.status, disease.isMain, disease.startDate, disease.endDate]),
  ]);

/** 特別の料金を、まだ選んでいない薬の数 */
function countUnjudged(orders: OrderView[], check: OtcCheck | undefined) {
  if (!check || check.automaticReason) return 0;
  return orders
    .flatMap(({ content }) => (content.__typename === "Prescription" ? content.rps.flatMap((rp) => rp.items) : []))
    .filter(
      ({ item, otcSimilarJudgement }) =>
        !otcSimilarJudgement && check.medicines.some((m) => m.facilityMedicineId === item.facilityMedicineId),
    ).length;
}

function OrderActions({
  view,
  onIssue,
  onEdit,
  onCancel,
}: {
  view: OrderView;
  onIssue: (view: OrderView) => void;
  onEdit: (target: OrderTarget) => void;
  onCancel: (view: OrderView) => void;
}) {
  const { order, content } = view;
  const isOutside = content.__typename === "Prescription" && content.rps[0]?.rp.dispensing === "院外";
  return (
    <>
      {isOutside && order.status !== "未承認" && (
        <Button variant="ghost" size="xs" className="text-info hover:text-info" onClick={() => onIssue(view)}>
          {issueLabel(order)}
        </Button>
      )}
      <Button
        variant="ghost"
        size="xs"
        className="text-info hover:text-info"
        aria-label={`${order.kind}を直す`}
        onClick={() => onEdit({ kind: order.kind, previous: view })}
      >
        直す
      </Button>
      {order.status !== "取消未承認" && (
        <MoreMenu
          label={`${order.kind}のほかの操作`}
          actions={[{ label: "取り消す", isQuiet: true, onSelect: () => onCancel(view) }]}
        />
      )}
    </>
  );
}

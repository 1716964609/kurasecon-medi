"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useId, useRef, useState } from "react";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientBand } from "@/fake/screens/layout/patient-band";
import { WorkLayout } from "@/components/layout/work-layout";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { createAccounting } from "@/fake/calculate";
import { nextId, useFakeStore } from "@/fake/store";
import type { Order, OrderContent, OtcJudgement, Prescription, Session } from "@/fake/types";
import { Notice } from "@/components/notice";
import { formatDateTime, formatShortDate } from "@/lib/format";
import { useShortcuts } from "@/lib/use-shortcuts";
import { accidentOptions } from "@/fake/screens/accidents/combination";
import { DiseaseDialog } from "@/fake/screens/diseases/disease-dialog";
import { IssueDialog } from "@/fake/screens/orders/issue-dialog";
import { OrderCard } from "@/fake/screens/orders/order-card";
import { OrderDialog, type OrderTarget } from "@/fake/screens/orders/order-dialog";
import { ChartImages } from "@/features/records/chart-images";
import { PastRecords } from "./past-records";
import { SchemaDialog } from "@/features/consultation/schema-dialog";
import { useDocuments } from "./use-documents";
import { PregnancyCheck } from "@/fake/screens/orders/pregnancy-check";
import { copyPrescription, needsPregnancyAnswer, unjudgedMedicines } from "@/fake/screens/orders/prescription";
import { SetDialog } from "@/fake/screens/orders/set-dialog";
import { contentOf, useOrders } from "@/fake/screens/orders/use-orders";
import { receiptOptions } from "@/fake/screens/patient/combinations";
import { RecordingDialog } from "@/fake/screens/records/recording-dialog";

/** S04 診察（UC-027、UC-029、UC-034、UC-035、UC-046） */
export function ConsultationScreen({ params }: { params: Promise<{ sessionId: string }> }) {
  const { sessionId } = use(params);
  const session = useFakeStore().data.sessions.find((s) => s.id === sessionId);

  if (!session) {
    return (
      <main className="flex flex-1 flex-col items-center justify-center gap-4">
        <p>この受付は見つかりません。取り消された可能性があります。</p>
        <Link href="/reception" className={buttonVariants({ variant: "secondary" })}>
          外来受付に戻る
        </Link>
      </main>
    );
  }
  return <Consultation key={session.id} session={session} />;
}

/** 外来で出せるオーダー。数字は、追加を開くキー */
const ORDER_KINDS = ["処方", "注射", "検体検査", "生体検査", "照射", "リハビリ", "会計依頼"] as const;

function Consultation({ session }: { session: Session }) {
  const { data, update } = useFakeStore();
  const router = useRouter();
  const noteId = useId();
  const { add, replace } = useOrders();
  const [orderTarget, setOrderTarget] = useState<OrderTarget | null>(null);
  const [dialog, setDialog] = useState<"傷病名" | "セット" | "録音" | "シェーマ" | null>(null);
  const [movedCount, setMovedCount] = useState(0);
  const photoInput = useRef<HTMLInputElement>(null);
  const { isDoctor, write, addText, addImages, settle, addDiseases } = useDocuments();
  const [issuing, setIssuing] = useState<(Order & Prescription) | null>(null);

  const today = session.scheduledAt.slice(0, 10);
  const patient = data.patients.find((p) => p.id === session.patientId)!;
  const { content: note = "", images = [], proxyBy } = data.documents.find((d) => d.sessionId === session.id) ?? {};
  const diseases = data.diseases.filter((d) => d.patientId === patient.id);
  const orders = data.orders.filter((o) => o.sessionId === session.id);
  const pastSessions = data.sessions
    .filter((s) => s.patientId === patient.id && s.scheduledAt < session.scheduledAt)
    .sort((a, b) => b.scheduledAt.localeCompare(a.scheduledAt));

  // ほかの人が開いている間と、送信したあとは、見るだけにする（BR-057）
  const lock = data.editLocks.find((l) => l.sessionId === session.id && l.staff !== data.currentStaff);
  const canEdit = session.status === "診察中" && !lock;
  const stay = data.hospitalizations.find((h) => h.patientId === patient.id && h.status === "入院中");
  const prescribed = orders.flatMap((o) =>
    o.kind === "処方" ? o.rps.flatMap((rp) => rp.items.map((item) => item.medicine)) : [],
  );
  const unjudged = orders.flatMap((order) => (order.kind === "処方" ? unjudgedMedicines(order, today) : []));

  useShortcuts(
    canEdit
      ? {
          ...Object.fromEntries(ORDER_KINDS.map((kind, index) => [index + 1, () => setOrderTarget({ kind })])),
          S: () => setDialog("セット"),
          D: () => setDialog("傷病名"),
          R: () => setDialog("録音"),
          I: () => photoInput.current?.click(),
          G: () => setDialog("シェーマ"),
        }
      : {},
  );

  function addOrders(contents: OrderContent[], startDate = today) {
    add(
      contents.map((content) => ({ content })),
      { patientId: patient.id, sessionId: session.id, startDate },
    );
  }

  function judge(order: Order & Prescription, rpIndex: number, itemIndex: number, otcJudgement: OtcJudgement) {
    replace(order.id, () => ({
      ...order,
      rps: order.rps.map((rp, i) =>
        i !== rpIndex
          ? rp
          : { ...rp, items: rp.items.map((item, j) => (j === itemIndex ? { ...item, otcJudgement } : item)) },
      ),
    }));
  }

  /** 外来で出したオーダーを、入院オーダーに変える（UC-034 の A7） */
  function moveToStay() {
    const ids = orders.map((o) => o.id);
    update((d) => ({
      orders: d.orders.map((o) =>
        ids.includes(o.id)
          ? {
              ...o,
              sessionId: undefined,
              hospitalizationId: stay!.id,
              ...(o.kind === "処方" && { dispensing: "院内" as const, category: "臨時" as const }),
            }
          : o,
      ),
    }));
    setMovedCount(movedCount + ids.length);
  }

  function finish() {
    update((d) => ({
      sessions: d.sessions.map((s) => (s.id === session.id ? { ...s, status: "会計待" } : s)),
      accountings: [
        ...d.accountings.filter((a) => a.sessionId !== session.id),
        createAccounting(session.id, d.orders, d),
      ],
    }));
    router.push(`/reception?selected=${session.id}`);
  }

  return (
    <WorkLayout
      band={<PatientBand patient={patient} today={today} status={session.status} currentTab="外来" />}
      past={
        <>
          <PastRecords
            sessions={pastSessions}
            documents={data.documents}
            orders={data.orders}
            onCopyText={canEdit ? (text) => addText(session.id, text) : undefined}
            onCopyOrder={
              canEdit
                ? (order) =>
                    addOrders([
                      order.kind === "処方" ? copyPrescription(order, { patient, on: today }) : contentOf(order),
                    ])
                : undefined
            }
          />
        </>
      }
      panelLabel="操作"
      panel={
        canEdit ? (
          <>
            <h2 className="pl-1 text-[0.8125rem] font-bold">オーダーを追加</h2>
            <ActionGroup>
              {ORDER_KINDS.map((kind, index) => (
                <ActionItem key={kind} shortcut={String(index + 1)} onClick={() => setOrderTarget({ kind })}>
                  {kind}
                </ActionItem>
              ))}
            </ActionGroup>
            <ActionGroup>
              <ActionItem shortcut="S" onClick={() => setDialog("セット")}>
                セットから入れる
              </ActionItem>
            </ActionGroup>
            <h2 className="pt-3 pl-1 text-[0.8125rem] font-bold">書き加える</h2>
            <ActionGroup>
              <ActionItem shortcut="D" onClick={() => setDialog("傷病名")}>
                傷病名
              </ActionItem>
              <ActionItem shortcut="R" onClick={() => setDialog("録音")}>
                録音して下書き
              </ActionItem>
              <ActionItem shortcut="I" onClick={() => photoInput.current?.click()}>
                写真を貼る
              </ActionItem>
              <ActionItem shortcut="G" onClick={() => setDialog("シェーマ")}>
                シェーマを描く
              </ActionItem>
            </ActionGroup>
            <div className="mt-auto flex flex-col gap-2.5 pt-6">
              {unjudged.length > 0 && (
                <p className="px-1 text-xs text-pending">特別の料金 {unjudged.length} 件が未選択</p>
              )}
              {proxyBy && <p className="px-1 text-xs text-pending">代行入力の承認がまだです</p>}
              <Button size="lg" disabled={unjudged.length > 0 || proxyBy !== undefined} onClick={finish}>
                終えて送信
              </Button>
            </div>
          </>
        ) : (
          <>
            <p className="px-1 text-muted-foreground">
              {lock
                ? "ほかの人が編集しているので、見るだけです。"
                : session.status === "受付"
                  ? "診察はまだ始まっていません。"
                  : "この診察は送信済みなので、直せません。"}
            </p>
            <Link
              href={`/reception?selected=${session.id}`}
              className={buttonVariants({ variant: "outline", className: "border-transparent" })}
            >
              外来受付に戻る
            </Link>
          </>
        )
      }
    >
      <div className="flex flex-wrap items-baseline gap-x-3">
        <h2 className="font-heading text-[1.375rem] font-semibold">今日の診療録</h2>
        <span className="font-medium">{formatDateTime(session.scheduledAt)}</span>
        <span className="ml-auto text-xs text-muted-foreground">
          {session.visitPurpose}　医師 {session.doctor}
        </span>
      </div>

      {session.patientMemo && (
        <p className="-mt-2 rounded-lg bg-info-soft px-3.5 py-2 text-info">受付から：{session.patientMemo}</p>
      )}

      {lock && (
        <Notice tone="pending" title={`${lock.staff} さんが編集しています`}>
          {formatDateTime(lock.at)} から開いています。終わるまでは、診療録を直せません。
        </Notice>
      )}
      {canEdit && !isDoctor && !proxyBy && (
        <Notice
          tone="info"
          title={`${data.currentStaff} さんが代わりに入力します`}
          action={`${session.doctor}（医師）に切り替える`}
          onAction={() => update(() => ({ currentStaff: session.doctor }))}
        >
          医師でない人が入力した内容は「未承認」になり、医師の確認を待ちます。下のボタンは、見本だけの操作です。
        </Notice>
      )}
      {proxyBy && (
        <Notice tone="pending" title={`未承認：${proxyBy} さんが代わりに入力しました`}>
          {isDoctor && canEdit ? (
            <span className="mt-1 flex gap-2">
              <Button size="sm" onClick={() => settle([session.id], true)}>
                承認する
              </Button>
              <Button variant="secondary" size="sm" onClick={() => settle([session.id], false)}>
                変更を破棄する
              </Button>
            </span>
          ) : (
            "医師が承認するまで、会計に送れません。"
          )}
        </Notice>
      )}
      {stay && canEdit && (
        <Notice
          tone="pending"
          title="この患者は入院中です"
          action={orders.length > 0 ? `今日のオーダー ${orders.length} 件を、入院オーダーに変える` : undefined}
          onAction={moveToStay}
        >
          {movedCount > 0
            ? `${movedCount} 件を入院オーダーに変えました。「オーダー」のタブで見られます。`
            : "外来で出したオーダーは、入院オーダーに変えられます。"}
        </Notice>
      )}

      <div className="flex flex-col gap-2">
        <Label htmlFor={noteId} className="text-xs font-normal text-muted-foreground">
          本文
        </Label>
        <Textarea
          id={noteId}
          className="min-h-32 bg-paper px-4 py-3 leading-loose disabled:bg-paper disabled:opacity-100"
          disabled={!canEdit}
          value={note}
          onChange={(event) => write(session.id, () => ({ content: event.target.value }))}
        />
        <ChartImages
          images={images}
          onRemove={
            canEdit
              ? (id) => write(session.id, (doc) => ({ images: doc.images?.filter((image) => image.id !== id) }))
              : undefined
          }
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
            addImages(
              session.id,
              files.map((file) => ({ title: file.name.replace(/\.[^.]+$/, ""), url: URL.createObjectURL(file) })),
            );
            event.target.value = "";
          }}
        />
      </div>

      <section aria-label="傷病名">
        <h3 className="mb-1 text-[0.9375rem] font-bold">傷病名</h3>
        {diseases.length === 0 && <p className="py-2 text-muted-foreground">まだありません。</p>}
        <ul className="divide-y border-b">
          {diseases.map((disease) => (
            <li key={disease.id} className="flex items-center gap-3 py-2">
              <span className={disease.isMain ? "font-bold" : undefined}>{disease.displayName}</span>
              {disease.isMain && <Badge variant="secondary">主病</Badge>}
              {disease.proxyBy && <Badge variant="pending">未承認</Badge>}
              <span className="ml-auto text-xs text-muted-foreground">
                {disease.icd10}　{formatShortDate(disease.startDate)} から
              </span>
            </li>
          ))}
        </ul>
      </section>

      <section aria-label="今日のオーダー" className="flex flex-col gap-2.5">
        <h3 className="text-[0.9375rem] font-bold">今日のオーダー</h3>
        {orders.length === 0 && <p className="py-2 text-muted-foreground">まだありません。</p>}
        {canEdit && needsPregnancyAnswer(prescribed, patient, today) && <PregnancyCheck patientId={patient.id} />}
        {orders.map((order) => (
          <OrderCard
            key={order.id}
            order={order}
            on={today}
            onJudge={
              canEdit && order.kind === "処方"
                ? (rpIndex, itemIndex, judgement) => judge(order, rpIndex, itemIndex, judgement)
                : undefined
            }
            actions={
              <>
                {order.kind === "処方" && order.dispensing === "院外" && (
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-info hover:text-info"
                    disabled={unjudgedMedicines(order, today).length > 0 || order.status === "未承認"}
                    onClick={() => setIssuing(order)}
                  >
                    処方箋
                  </Button>
                )}
                {canEdit && (
                  <>
                    <Button
                      variant="ghost"
                      size="xs"
                      className="text-info hover:text-info"
                      onClick={() => setOrderTarget({ kind: order.kind, order })}
                    >
                      直す
                    </Button>
                    <Button
                      variant="ghost"
                      size="xs"
                      className="text-muted-foreground"
                      aria-label={`${order.kind}を取り消す`}
                      onClick={() => update((d) => ({ orders: d.orders.filter((o) => o.id !== order.id) }))}
                    >
                      取り消す
                    </Button>
                  </>
                )}
              </>
            }
          />
        ))}
      </section>

      <DiseaseDialog
        open={dialog === "傷病名"}
        onOpenChange={(open) => !open && setDialog(null)}
        masters={data.diseaseMasters}
        receipts={receiptOptions(data, patient, today)}
        accidents={accidentOptions(data, patient.id)}
        today={today}
        onSave={(input) => {
          addDiseases([{ ...input, patientId: patient.id }]);
          setDialog(null);
        }}
      />
      <OrderDialog
        target={orderTarget}
        patient={patient}
        scope="外来"
        today={today}
        onClose={() => setOrderTarget(null)}
        onSave={({ content, startDate, endDate }) => {
          const { order } = orderTarget!;
          if (order) replace(order.id, (o) => ({ ...o, ...content, startDate, endDate }) as Order);
          else
            add([{ content, startDate, endDate }], {
              patientId: patient.id,
              sessionId: session.id,
            });
          setOrderTarget(null);
        }}
      />
      <SetDialog
        open={dialog === "セット"}
        onOpenChange={(open) => !open && setDialog(null)}
        uses={["外来診療録", "会計依頼"]}
        today={today}
        onExpand={(set, startDate) => {
          if (set.record) addText(session.id, set.record);
          addDiseases(
            set.diseases
              .filter((name) => !diseases.some((disease) => disease.displayName === name))
              .map((name, index) => ({
                patientId: patient.id,
                displayName: name,
                icd10: data.diseaseMasters.find((m) => m.name === name)?.icd10 ?? "",
                isMain: diseases.length === 0 && index === 0,
                isSuspected: false,
                scope: "外来",
                startDate,
              })),
          );
          addOrders(
            set.orders.map((order) =>
              order.kind === "処方" ? copyPrescription(order, { patient, on: today }) : order,
            ),
            startDate,
          );
          setDialog(null);
        }}
      />
      <RecordingDialog
        open={dialog === "録音"}
        onOpenChange={(open) => !open && setDialog(null)}
        kinds={["診察SOAP", "IC"]}
        onSave={({ content, vitals }) => {
          addText(session.id, content);
          if (vitals)
            update((d) => ({
              measurements: [
                ...d.measurements,
                {
                  id: nextId(d.measurements),
                  patientId: patient.id,
                  category: "バイタルサイン",
                  at: d.now,
                  by: d.currentStaff,
                  values: vitals,
                },
              ],
            }));
          setDialog(null);
        }}
      />
      <SchemaDialog
        open={dialog === "シェーマ"}
        onClose={() => setDialog(null)}
        onSave={(image) => {
          addImages(session.id, [image]);
          setDialog(null);
        }}
      />
      <IssueDialog order={issuing} patient={patient} onClose={() => setIssuing(null)} />
    </WorkLayout>
  );
}

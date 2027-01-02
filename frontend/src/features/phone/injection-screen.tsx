"use client";

import { CheckIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { use, useEffect, useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { scheduledTimeOf } from "@/features/administration/administration";
import { AdministrationPanel, SKIP } from "@/features/administration/administration-panel";
import { usePerformerVerification, useThreePointCheck } from "@/features/administration/three-point-check";
import { AllergyNote } from "@/features/orders/allergy-note";
import { describeMedicines, describeRp } from "@/features/orders/order-summary";
import { isRemaining, useWardInjections, type WardInjection } from "@/features/wards/ward-injections";
import { useAction } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { cn } from "@/lib/utils";
import { BarcodeCamera } from "./barcode-camera";
import { showFlash } from "./flash";
import { PatientAlertRow, PatientTitle } from "./patient-title";
import { Card, EmptyCard, PhonePage } from "./phone-page";
import { usePhoneWard } from "./phone-ward";

const LIST = "/m/injections";

/** 一回分の注射。自分、患者、薬の順に確かめてから、投与を記録する（UC-049、UC-050） */
export function InjectionScreen({ params }: { params: Promise<{ taskId: string }> }) {
  const { taskId } = use(params);
  const now = useNow();
  return now && <Injection key={taskId} taskId={taskId} now={now} />;
}

function Injection({ taskId, now }: { taskId: string; now: string }) {
  const { ward } = usePhoneWard(now.slice(0, 10));
  const query = useWardInjections(ward?.id, now.slice(0, 10));
  const performer = usePerformerVerification();
  const dose = query.data?.find(({ id }) => id === taskId);

  if (dose && isRemaining(dose) && performer.data)
    return <CheckScreen dose={dose} now={now} verifiedAt={performer.data.home.staff.performerVerifiedAt} />;
  return (
    <PhonePage
      title={dose ? <PatientTitle name={dose.patient.name} detail={dose.roomName ?? undefined} /> : "注射の実施"}
      back={LIST}
      below={dose && <PatientAlertRow patientId={dose.patient.id} alerts={dose.alerts} />}
    >
      <Loaded query={{ ...query, data: performer.data && query.data, error: query.error ?? performer.error }}>
        {() =>
          dose ? (
            // もう終わったもの。取り消しと履歴は、パソコンと同じ操作を使う
            <AdministrationPanel
              dose={dose}
              rp={dose.rp}
              patient={dose.patient}
              heading={<h2 className="text-lg font-bold">{scheduledTimeOf(dose.task)} の注射</h2>}
            />
          ) : (
            <EmptyCard>この病棟の今日の注射に、見つかりません。</EmptyCard>
          )
        }
      </Loaded>
    </PhonePage>
  );
}

function CheckScreen({ dose, now, verifiedAt }: { dose: WardInjection; now: string; verifiedAt: string | null }) {
  const router = useRouter();
  const act = useAction();
  const { task, rp, patient } = dose;
  const check = useThreePointCheck({ task, patientId: patient.id, now, verifiedAt });
  const { step, isSending, reset } = check;
  const [password, setPassword] = useState("");
  const [isSkipping, setIsSkipping] = useState(false);

  // 画面は裏に残ることがある。離れたら、戻ったときに患者と薬を確かめ直す
  useEffect(() => reset, [reset]);

  const finish = (message: string) => {
    showFlash(message);
    router.replace(LIST);
  };

  return (
    <PhonePage
      back={LIST}
      title={<PatientTitle name={patient.name} detail={dose.roomName ?? undefined} />}
      below={<PatientAlertRow patientId={patient.id} alerts={dose.alerts} />}
      footer={
        <>
          <Button variant="secondary" size="lg" className="px-5" onClick={() => setIsSkipping(true)}>
            投与できない
          </Button>
          <Button
            size="lg"
            className="flex-1"
            disabled={step < 4 || isSending}
            onClick={() =>
              check.submit(async () => {
                await check.record();
                finish(`${patient.name} さんの注射を記録しました`);
              })
            }
          >
            投与を記録する
          </Button>
        </>
      }
    >
      {(step === 2 || step === 3) && (
        <BarcodeCamera
          // 患者から薬に移っても、カメラは開いたままにする
          label={step === 2 ? "リストバンドを読み取る" : "注射ラベルを読み取る"}
          paused={isSending}
          onRead={check.read}
          onReadSample={check.readSample}
        />
      )}
      <Refusal reasons={check.reasons} />
      {step === 4 && (
        <Notice tone="done" title="すべて一致しました">
          薬剤、患者、日付がオーダーと合っています。投薬してから、記録してください。
        </Notice>
      )}
      <Card>
        <p className="text-base font-bold">
          {scheduledTimeOf(task)}　{describeMedicines(rp)}
        </p>
        <p className="text-[0.8125rem] text-muted-foreground">{describeRp(rp)}</p>
        <div className="mt-2 flex flex-col gap-2 empty:hidden">
          <AllergyNote patientId={patient.id} kind="注射" />
        </div>
      </Card>
      <Card>
        <ol className="divide-y">
          <Step number={1} title="自分" current={step}>
            {step > 1 && check.performer}
          </Step>
          {step === 1 && (
            <li className="flex flex-col gap-2 py-3">
              <form
                className="flex gap-2"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (password) check.verifyPerformer(password);
                  setPassword("");
                }}
              >
                <Input
                  type="password"
                  aria-label={`${check.performer} さんのパスワード`}
                  placeholder={`${check.performer} さんのパスワード`}
                  // ブラウザが代わりに入れると、本人を確かめられない
                  autoComplete="one-time-code"
                  className="h-11"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                />
                <Button type="submit" className="h-11" disabled={isSending || !password}>
                  確認
                </Button>
              </form>
              {check.verifyDemoPerformer && (
                <Button
                  variant="secondary"
                  className="h-11 px-2"
                  disabled={isSending}
                  onClick={check.verifyDemoPerformer}
                >
                  見本の職員なので、入れずに確かめる
                </Button>
              )}
            </li>
          )}
          <Step number={2} title="患者" current={step}>
            {step > 2 && `${patient.name}　${patient.patientNumber}`}
          </Step>
          <Step number={3} title="薬" current={step}>
            {step > 3 && "注射ラベルがオーダーと合っています"}
          </Step>
        </ol>
      </Card>
      {isSkipping && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setIsSkipping(false)}
          title="今回の投与をスキップ"
          description={`${patient.name}　${scheduledTimeOf(task)}　${describeMedicines(rp)}`}
          fields={[{ name: "reason", label: "理由", required: true, maxLength: 200 }]}
          action="スキップする"
          onSave={async ({ reason }) => {
            await act(SKIP, { taskId: task.id, reason });
            finish(`${patient.name} さんの注射をスキップしました`);
          }}
        />
      )}
    </PhonePage>
  );
}

/** 三つの確認の一つ。終わったものには印を、いま確かめるものには輪を付ける */
function Step({
  number,
  title,
  current,
  children,
}: {
  number: number;
  title: string;
  current: number;
  children: React.ReactNode;
}) {
  const isDone = current > number;
  return (
    <li className="flex min-h-12 items-center gap-3 py-2" aria-current={current === number ? "step" : undefined}>
      <span
        aria-hidden
        className={cn(
          "flex size-7 flex-none items-center justify-center rounded-full border-2 font-bold",
          isDone
            ? "border-done bg-done text-white"
            : current === number
              ? "border-primary text-primary"
              : "border-border text-muted-foreground",
        )}
      >
        {isDone ? <CheckIcon className="size-4" strokeWidth={3} /> : number}
      </span>
      <strong className={cn(current < number && "font-normal text-muted-foreground")}>{title}</strong>
      <span className="text-[0.8125rem]">{children}</span>
    </li>
  );
}

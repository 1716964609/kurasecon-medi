import { useCallback, useState } from "react";
import { graphql } from "@/gql";
import { execute, isDemoStaff, verifyPerformerAsDemo } from "@/lib/api";
import { toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { useQuery } from "@tanstack/react-query";
import type { Dose } from "./administration";
import { readInsteadOfReader } from "./barcode-reader";

const PERFORMER = graphql(`
  query PerformerVerification {
    home {
      staff {
        performerVerifiedAt
      }
    }
  }
`);

const VERIFY_PERFORMER = graphql(`
  mutation VerifyPerformer($password: String!) {
    verifyPerformer(password: $password)
  }
`);

const VERIFY = graphql(`
  query VerifyAdministration($taskId: Long!, $wristbandCode: String!, $labelCode: String) {
    verifyAdministration(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {
      status
    }
  }
`);

const ADMINISTER = graphql(`
  mutation Administer($taskId: Long!, $wristbandCode: String!, $labelCode: String!) {
    administer(taskId: $taskId, wristbandCode: $wristbandCode, labelCode: $labelCode) {
      status
    }
  }
`);

/** 実施者の認証が効く長さ（BR-124） */
const VERIFIED_MS = 5 * 60_000;

/** 前に実施者を確かめた時刻。読み終わるまで data は空 */
export const usePerformerVerification = () => useData(PERFORMER, {});

/** 三点認証（UC-049）の進み具合。実施者、患者、薬の順に確かめる。パソコンとスマートフォンで同じものを使う */
export function useThreePointCheck({
  task,
  patientId,
  now,
  verifiedAt,
}: {
  task: Dose["task"];
  patientId: number;
  now: string;
  verifiedAt: string | null;
}) {
  const act = useAction();
  const { isSending, reasons, submit, clear } = useSubmit();
  const performer = useMe()?.staff.name ?? "";
  // 見本の職員のパスワードは画面に出していないので、入れなくても確かめられるようにする
  const isDemo = useQuery({ queryKey: ["demo-staff"], queryFn: isDemoStaff, staleTime: Infinity }).data ?? false;
  const [verifiedUntil, setVerifiedUntil] = useState(verifiedAt ? Date.parse(verifiedAt) + VERIFIED_MS : 0);
  const [wristbandCode, setWristbandCode] = useState<string | null>(null);
  const [labelCode, setLabelCode] = useState<string | null>(null);

  // 5 分が過ぎたら、実施者の確認からやり直す（A2）。確かめた患者と薬はそのまま残す
  const isPerformerVerified = Date.parse(toOffset(now)) < verifiedUntil;
  const step = !isPerformerVerified ? 1 : !wristbandCode ? 2 : !labelCode ? 3 : 4;

  const verifyPerformer = (password: string) =>
    submit(async () => {
      const answer = await execute(VERIFY_PERFORMER, { password });
      setVerifiedUntil(Date.parse(answer.verifyPerformer));
    });
  const verifyDemoPerformer = () =>
    submit(async () => setVerifiedUntil(Date.parse((await verifyPerformerAsDemo()).verifyPerformer)));

  const readWristband = (read: () => string | Promise<string>) =>
    submit(async () => {
      const code = await read();
      await execute(VERIFY, { taskId: task.id, wristbandCode: code, labelCode: null });
      setWristbandCode(code);
    });
  const readLabel = (read: () => string | Promise<string>) =>
    submit(async () => {
      const code = await read();
      await execute(VERIFY, { taskId: task.id, wristbandCode: wristbandCode!, labelCode: code });
      setLabelCode(code);
    });

  return {
    step,
    performer,
    isSending,
    reasons,
    submit,
    clear,
    verifyPerformer,
    verifyDemoPerformer: isDemo ? verifyDemoPerformer : undefined,
    /** 2 なら患者、3 なら薬として読む */
    read(code: string) {
      if (step === 2) return readWristband(() => code);
      // カメラにまだ映っているリストバンドを、薬として読まない
      if (code !== wristbandCode) return readLabel(() => code);
    },
    readSample: () =>
      step === 2
        ? readWristband(() => readInsteadOfReader("リストバンド", patientId, task))
        : readLabel(() => readInsteadOfReader("注射ラベル", patientId, task)),
    /** 確かめた患者と薬を忘れる */
    reset: useCallback(() => {
      setWristbandCode(null);
      setLabelCode(null);
    }, []),
    /** すべて確かめてから、投与を記録する */
    record: () => act(ADMINISTER, { taskId: task.id, wristbandCode: wristbandCode!, labelCode: labelCode! }),
  };
}

import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { AiRemainingQuery, DraftFieldsFragment } from "@/gql/graphql";
import { useData } from "@/lib/query";

type AiFunction = AiRemainingQuery["aiRemaining"][number]["function"];
type AiSource = DraftFieldsFragment["madeBy"];

export const AI_REMAINING = graphql(`
  query AiRemaining {
    aiRemaining {
      function
      remaining
    }
  }
`);

/**
 * 今日、本物の AI をあと何回使えるか。0 は使い切った、null は本物の AI につないでいない。
 * 届くまでは undefined。何が外に送られるかを伝える前に、送らせない
 */
export function useAiRemaining(of: AiFunction) {
  const { data } = useData(AI_REMAINING, {});
  return data?.aiRemaining.find((one) => one.function === of)?.remaining;
}

const WHY_SAMPLE = {
  見本: "このサーバーは、AI につないでいません。",
  上限で見本: "今日の AI の回数を使い切りました。朝 5 時に、また使えます。",
  応答なしで見本: "AI が応答しませんでした。",
};

/** 使う前に、外に送るものと、残りの回数を伝える */
export function AiNotice({
  remaining,
  title,
  sends,
  caution,
  sample,
}: {
  remaining: number | null | undefined;
  title: string;
  /** 外に送るもの。文の初めに置く */
  sends: string;
  /** 送る前に、気を付けてもらうこと */
  caution?: string;
  /** 本物の AI を使わないときに、代わりに出るもの */
  sample: string;
}) {
  if (remaining === undefined) return null;
  if (!remaining) {
    return (
      <Notice tone="info" title={`${sample}が出ます`}>
        {WHY_SAMPLE[remaining === 0 ? "上限で見本" : "見本"]}外には何も送りません。
      </Notice>
    );
  }
  return (
    <Notice tone="info" title={title}>
      {sends}外の AI（OpenAI）に送ります。{caution}今日は、あと {remaining} 回使えます。
    </Notice>
  );
}

/** 本物の AI を使わずに作ったものだと伝える */
export function SampleNotice({ madeBy, title, children }: { madeBy: AiSource; title: string; children: string }) {
  if (madeBy === "本物") return null;
  return (
    <Notice tone="info" title={title}>
      {WHY_SAMPLE[madeBy]}
      {children}
    </Notice>
  );
}

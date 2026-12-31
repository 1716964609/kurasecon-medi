import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { graphql } from "@/gql";
import type { HintFieldsFragment } from "@/gql/graphql";
import { execute } from "@/lib/api";
import { useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { useMe } from "@/lib/use-me";

graphql(`
  fragment HintFields on CalculationHintView {
    itemName
    answeredByName
    canAnswer
    patient {
      id
      patientNumber
      name
    }
    hint {
      id
      sessionId
      hospitalizationId
      serviceDate
      lastServiceDate
      hintKey
      kind
      severity
      message
      source
      responsibleRole
      status
      answer
      answeredAt
    }
  }
`);

const REFRESH = graphql(`
  mutation RefreshHints($sessionId: Long!) {
    refreshCalculationHints(sessionId: $sessionId) {
      isEnabled
      isAvailable
      hints {
        ...HintFields
      }
    }
  }
`);

const HINTS = graphql(`
  query Hints($sessionId: Long, $hospitalizationId: Long) {
    calculationHints(sessionId: $sessionId, hospitalizationId: $hospitalizationId) {
      ...HintFields
    }
  }
`);

const OPEN_HINTS = graphql(`
  query OpenHints {
    openCalculationHints {
      ...HintFields
    }
  }
`);

export const ANSWER_HINT = graphql(`
  mutation AnswerHint($id: Long!, $answer: CalculationHintAnswer!) {
    answerCalculationHint(id: $id, answer: $answer) {
      ...HintFields
    }
  }
`);

export const REASSIGN_HINT = graphql(`
  mutation ReassignHint($id: Long!, $responsibleRole: ResponsibleRole!) {
    reassignCalculationHint(id: $id, responsibleRole: $responsibleRole) {
      ...HintFields
    }
  }
`);

export type HintView = HintFieldsFragment;
export type Hint = HintView["hint"];
export type ResponsibleRole = Hint["responsibleRole"];

export const RESPONSIBLE_ROLES = ["医師", "看護師", "療法士"] as const satisfies ResponsibleRole[];
export const HINT_KINDS = ["記録の不足", "請求できないおそれ", "算定漏れのおそれ"] as const satisfies Hint["kind"][];

/** 色の意味は、会計の問題と同じ（BR-402） */
export const HINT_TONES = {
  "赤（確定できない）": "problem",
  "黄（請求に問題のおそれ）": "pending",
  "青（要確認）": "info",
} as const satisfies Record<Hint["severity"], string>;

/** 見送るときの答えと、その意味（BR-408） */
export const ANSWERS = [
  { answer: "行っていない", meaning: "この診療は、していません。会計で自動では算定しません" },
  { answer: "当てはまらない", meaning: "行いましたが、この条件には当たりません" },
  { answer: "書いてある", meaning: "記載はあります。システムが見つけられませんでした" },
  { answer: "このまま進める", meaning: "分かったうえで、直さずに進めます" },
] as const satisfies { answer: NonNullable<Hint["answer"]>; meaning: string }[];

export const isShown = ({ hint }: HintView) => hint.status === "表示中";

/** 入力と読み込みが落ち着くまで待つ時間 */
const SETTLE_MS = 500;
const RETRY_MS = 700;
const RETRIES = 3;

/** 前の試算がまだ動いているときは、断られる（Q-410）。少し待って、もう一度頼む */
async function refreshHints(sessionId: number, signal: AbortSignal) {
  for (let left = RETRIES; ; left--) {
    const { refreshCalculationHints: result } = await execute(REFRESH, { sessionId });
    if (!result.isEnabled || result.isAvailable || left === 0) return result;
    await new Promise((resolve) => setTimeout(resolve, RETRY_MS));
    signal.throwIfAborted();
  }
}

/**
 * 診察中の手がかり（UC-090）。content は、保存した診療録、オーダー、傷病名をまとめた文字列で、変わるたびに調べ直す。
 * 調べている間は前の結果を見せる。失敗しても、保存には影響しない（NFR-053）
 */
export function useSessionHints(sessionId: number, content: string, enabled: boolean) {
  const settled = useDebounced(content, SETTLE_MS);
  return useQuery({
    queryKey: [REFRESH.toString(), { sessionId }, settled],
    queryFn: ({ signal }) => refreshHints(sessionId, signal),
    enabled,
    retry: false,
    refetchOnWindowFocus: false,
    placeholderData: keepPreviousData,
  });
}

/** その診療日に、算定ナビを使っているか（NFR-056） */
export function useHintsStarted(on: string) {
  const startedOn = useMe()?.medicalInstitution.hintStartedOn;
  return !!startedOn && startedOn <= on;
}

/** 会計とコストカレンダーに並べる、これまでの手がかりと答え */
export const useHints = (target: { sessionId: number } | { hospitalizationId: number }, enabled: boolean) =>
  useData(HINTS, { sessionId: null, hospitalizationId: null, ...target }, { enabled }).data?.calculationHints ?? [];

/** 自分の職種が答える、入院の手がかり（UC-091 の手順 4） */
export const useOpenHints = (enabled: boolean) => useData(OPEN_HINTS, {}, { enabled, pollSeconds: 60 });

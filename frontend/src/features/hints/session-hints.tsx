"use client";

import { isShown, useSessionHints } from "./hint";
import { HintList } from "./hint-list";

/** 診察の画面の「算定の確認」（UC-090）。使い始めていない医療機関では、何も出さない（NFR-056） */
export function SessionHints({
  sessionId,
  content,
  isBlank,
}: {
  sessionId: number;
  content: string;
  /** 診療録もオーダーも、まだないか */
  isBlank: boolean;
}) {
  const { data, isError } = useSessionHints(sessionId, content, true);
  if (data && !data.isEnabled) return null;
  if (!data && !isError) return null;
  const hints = data?.hints.filter(isShown) ?? [];
  const isUnavailable = isError || !data?.isAvailable;

  return (
    <section aria-label="算定の確認" className="flex flex-col gap-1.5">
      <h2 className="flex items-baseline gap-2 pl-1 text-[0.8125rem] font-bold">
        算定の確認
        {!isUnavailable && hints.length > 0 && <span className="font-normal">{hints.length} 件</span>}
      </h2>
      {isUnavailable ? (
        <p className="px-1 text-xs text-muted-foreground">今は調べられません。診察はこのまま続けられます。</p>
      ) : hints.length === 0 ? (
        <p className="px-1 text-xs text-muted-foreground">
          {isBlank ? "診療録かオーダーを入れると、ここで確かめます。" : "足りないものは見つかりません。"}
        </p>
      ) : (
        <HintList hints={hints} />
      )}
    </section>
  );
}

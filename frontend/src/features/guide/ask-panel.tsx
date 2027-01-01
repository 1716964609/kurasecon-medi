import { SendHorizontalIcon, SparklesIcon } from "lucide-react";
import { useEffect, useRef } from "react";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { articlesOn, screenAt, type Role } from "@/guide";
import { MAX_QUESTION_LENGTH, sourcesOf, whoToAsk, type GuideAnswer } from "@/guide/ask";
import { Pairs } from "./article-body";
import type { useAsking } from "./use-asking";

const EXAMPLES = ["オーダーを取り消したい", "パスワードを忘れた", "返戻が来たらどうする"];

/** 手引きの中から、AI が答えを探す（C-005）。手引きにないことと、医療の判断には答えない */
export function AskPanel({
  asking: { turns, draft, setDraft, pending, isSending, error, ask },
  role,
  pathname,
  onRead,
}: {
  asking: ReturnType<typeof useAsking>;
  role: Role | undefined;
  pathname: string;
  onRead: (slug: string) => void;
}) {
  const end = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (turns.length > 0 || pending) end.current?.scrollIntoView({ block: "end" });
  }, [turns.length, pending]);

  const screen = screenAt(pathname);
  const here = screen
    ? articlesOn(screen.id, role)
        .mine.slice(0, 2)
        .map((article) => article.title)
    : [];

  return (
    <div className="flex min-h-full flex-col gap-4">
      <Notice tone="pending" title="AI の答えは、参考です">
        間違うことがあり、最終的な判断や院内の決まりの代わりにはなりません。その答えのとおりに行う前に、職場の人に確かめてください。
      </Notice>

      {turns.length === 0 && !pending && (
        <div className="flex flex-col items-start gap-2">
          <p className="text-muted-foreground">システムの使い方を、ふだんの言葉で聞けます。例：</p>
          {[...here, ...EXAMPLES].slice(0, 4).map((example) => (
            <button
              key={example}
              type="button"
              onClick={() => ask(example)}
              className="rounded-full bg-secondary px-3.5 py-1.5 text-left text-secondary-foreground outline-none hover:bg-accent focus-visible:ring-2 focus-visible:ring-ring"
            >
              {example}
            </button>
          ))}
        </div>
      )}

      <div aria-live="polite" className="flex flex-col gap-4">
        {turns.map(({ question, answer }, index) => (
          <div key={index} className="flex flex-col gap-2.5">
            <Question>{question}</Question>
            <Answer answer={answer} role={role} onRead={onRead} />
          </div>
        ))}
        {pending && (
          <>
            <Question>{pending}</Question>
            <p className="text-muted-foreground">手引きを探しています…</p>
          </>
        )}
      </div>

      <form
        className="sticky -bottom-4 -mx-5 mt-auto -mb-4 flex flex-col gap-1.5 bg-popover px-5 pt-2 pb-4"
        onSubmit={(event) => {
          event.preventDefault();
          ask(draft);
        }}
      >
        {error && <Notice tone="problem">{error}</Notice>}
        <div className="flex items-end gap-2 rounded-lg border border-input p-1.5 focus-within:ring-2 focus-within:ring-ring">
          <textarea
            aria-label="質問"
            aria-describedby="guide-ask-note"
            rows={2}
            maxLength={MAX_QUESTION_LENGTH}
            placeholder="例：退院の予定を変えたい"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={(event) => {
              if (event.key !== "Enter" || event.shiftKey || event.nativeEvent.isComposing) return;
              event.preventDefault();
              ask(draft);
            }}
            className="min-w-0 flex-1 resize-none bg-transparent px-2 py-1 outline-none placeholder:text-muted-foreground"
          />
          <Button type="submit" size="icon" aria-label="聞く" disabled={isSending || !draft.trim()}>
            <SendHorizontalIcon aria-hidden />
          </Button>
        </div>
        <p id="guide-ask-note" className="text-xs text-muted-foreground">
          患者の氏名や番号は、書かないでください。質問は、外の AI（OpenAI）に送ることがあります。
        </p>
      </form>
      <div ref={end} />
    </div>
  );
}

const ANSWERED_BY = {
  AI: "AI が、手引きをもとに書きました",
  検索: "手引きから、近い説明を抜き出しました",
  上限で検索: "今日の AI の回数を使い切ったので、手引きから抜き出しました",
};

const Question = ({ children }: { children: string }) => (
  <p className="max-w-[85%] self-end rounded-xl rounded-br-sm bg-accent px-3.5 py-2 whitespace-pre-wrap text-accent-foreground">
    {children}
  </p>
);

function Answer({
  answer,
  role,
  onRead,
}: {
  answer: GuideAnswer;
  role: Role | undefined;
  onRead: (slug: string) => void;
}) {
  if (answer.kind === "見つかった") {
    return (
      <div className="flex flex-col gap-2.5 leading-relaxed">
        <p className="flex items-center gap-1.5 text-xs text-muted-foreground">
          <SparklesIcon className="size-3.5" aria-hidden />
          {ANSWERED_BY[answer.by]}
        </p>
        <p className="whitespace-pre-wrap">{answer.text}</p>
        <Sources title="もとの説明" slugs={answer.sources} onRead={onRead} />
      </div>
    );
  }
  if (answer.kind === "患者の情報") {
    return (
      <Notice tone="problem" title="患者の情報は、送っていません">
        氏名、番号、生年月日を外して、もう一度聞いてください。例：「入院中の患者の退院日を変えたい」
      </Notice>
    );
  }
  if (answer.kind === "医療の判断") {
    return (
      <Notice tone="problem" title="医療の判断には、答えられません">
        診断、治療、薬の量、緊急度は、医師か薬剤師に確かめてください。急ぐときは、近くの医師か看護師をすぐに呼んでください。
      </Notice>
    );
  }
  return (
    <div className="flex flex-col gap-2.5 leading-relaxed">
      <p>手引きには、はっきりした答えがありませんでした。言い方を変えて聞くか、次の人に聞いてください。</p>
      <div className="rounded-lg bg-panel px-4 py-3">
        <Pairs items={whoToAsk(role).map(({ trouble, to }) => [trouble, to])} />
      </div>
      {answer.near.length > 0 && <Sources title="近いかもしれない説明" slugs={answer.near} onRead={onRead} />}
    </div>
  );
}

function Sources({ title, slugs, onRead }: { title: string; slugs: string[]; onRead: (slug: string) => void }) {
  return (
    <div className="flex flex-col items-start gap-1">
      <p className="text-xs text-muted-foreground">{title}</p>
      {sourcesOf(slugs).map((article) => (
        <button
          key={article.slug}
          type="button"
          onClick={() => onRead(article.slug)}
          className="text-left font-medium text-accent-foreground underline decoration-accent decoration-2 underline-offset-4 outline-none hover:decoration-tab-line focus-visible:ring-2 focus-visible:ring-ring"
        >
          {article.title}
        </button>
      ))}
    </div>
  );
}

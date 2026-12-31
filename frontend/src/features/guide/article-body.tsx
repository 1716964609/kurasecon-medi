import { ArrowRightIcon } from "lucide-react";
import type { Article } from "@/guide";
import { cn } from "@/lib/utils";

/** 使い方の説明の本文。ヘルプセンターと、画面の中の手引きの両方で使う */
export function ArticleBody({ article, className }: { article: Article; className?: string }) {
  return (
    <div className={cn("flex flex-col gap-5 leading-relaxed", className)}>
      <p>{article.lead}</p>
      <Steps steps={article.steps} />
      {article.next && <NextPeople next={article.next} />}
      {article.notes && (
        <GuideBlock title="気をつけること">
          <ul className="flex list-disc flex-col gap-1.5 pl-5">
            {article.notes.map((note) => (
              <li key={note}>{note}</li>
            ))}
          </ul>
        </GuideBlock>
      )}
      {article.troubles && (
        <GuideBlock title="困ったとき">
          <Pairs items={article.troubles.map(({ when, then }) => [when, then])} />
        </GuideBlock>
      )}
    </div>
  );
}

export function GuideBlock({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section>
      <h3 className="mb-2 font-bold">{title}</h3>
      {children}
    </section>
  );
}

/** 順番に行うこと。左の線で、続いていることを示す */
export function Steps({ steps }: { steps: string[] }) {
  return (
    <ol className="flex flex-col">
      {steps.map((step, index) => (
        <li key={step} className="group flex gap-3">
          <span className="flex flex-none flex-col items-center">
            <span className="flex size-6 items-center justify-center rounded-full bg-accent text-xs font-bold text-accent-foreground">
              {index + 1}
            </span>
            <span className="w-px flex-1 bg-accent group-last:hidden" aria-hidden />
          </span>
          <p className="pt-0.5 pb-3.5 group-last:pb-0">{step}</p>
        </li>
      ))}
    </ol>
  );
}

/** 終わったあと、だれに渡るか */
export function NextPeople({ next }: { next: NonNullable<Article["next"]> }) {
  return (
    <section className="rounded-lg bg-secondary px-4 py-3.5 text-secondary-foreground">
      <h3 className="mb-2 font-bold">このあと</h3>
      <ul className="flex flex-col gap-2">
        {next.map(({ to, what }) => (
          <li key={to} className="flex gap-2">
            <ArrowRightIcon className="mt-1 size-4 flex-none" aria-hidden />
            <p>
              <b>{to}</b>
              <span className="block">{what}</span>
            </p>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** 左に困りごと、右に答え。狭いところでは縦に並べる */
export function Pairs({ items }: { items: [question: string, answer: string][] }) {
  return (
    <dl className="flex flex-col divide-y">
      {items.map(([question, answer]) => (
        <div key={question} className="py-2.5 first:pt-0 last:pb-0">
          <dt className="font-medium text-accent-foreground">{question}</dt>
          <dd className="mt-0.5">{answer}</dd>
        </div>
      ))}
    </dl>
  );
}

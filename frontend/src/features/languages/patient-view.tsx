"use client";

import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import { cn } from "@/lib/utils";
import { langOf } from "./language";
import { PHRASES, translate, type PhraseName } from "./phrases";

/** D43 患者に見せる画面。大きな文字で、日本語と患者の言語を並べる。職員の画面の、ほかの情報は出さない（NFR-063） */
export function PatientView({
  title,
  language = "日本語",
  onClose,
  children,
}: {
  title: PhraseName | { text: string };
  /** 決まった文を見出しにするとき、その訳も出す */
  language?: string;
  onClose: () => void;
  children: React.ReactNode;
}) {
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex h-[calc(100dvh-2rem)] flex-col gap-7 overflow-y-auto p-10 text-xl leading-relaxed sm:max-w-[calc(100vw-2rem)]">
        <DialogTitle className="text-[1.75rem]">
          {typeof title === "string" ? <BilingualPhrase name={title} language={language} /> : title.text}
        </DialogTitle>
        {children}
      </DialogContent>
    </Dialog>
  );
}

/** 決まった文を、日本語と患者の言語で並べる */
export function BilingualPhrase({
  name,
  language,
  className,
}: {
  name: PhraseName;
  language: string;
  className?: string;
}) {
  const translated = translate(name, language);
  return (
    <span className={cn("flex flex-col", className)}>
      {translated && (
        <span lang={langOf(translated.language)} className="font-bold">
          {translated.text}
        </span>
      )}
      <span className={translated ? "text-base" : "font-bold"}>{PHRASES[name].日本語}</span>
    </span>
  );
}

/** 患者が指で押して答える、大きなボタン */
export function AnswerButtons<Answer extends PhraseName>({
  label,
  answers,
  value,
  language,
  disabled = [],
  onAnswer,
}: {
  label: string;
  answers: readonly Answer[];
  value?: Answer | null;
  language: string;
  disabled?: readonly Answer[];
  onAnswer: (answer: Answer) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-4">
      {answers.map((answer) => (
        <button
          key={answer}
          type="button"
          aria-pressed={value === undefined ? undefined : value === answer}
          disabled={disabled.includes(answer)}
          className={cn(
            "min-h-20 min-w-56 flex-1 rounded-2xl bg-secondary px-6 py-4 text-center outline-none hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring disabled:opacity-40",
            value === answer && "bg-primary text-primary-foreground hover:bg-primary",
          )}
          onClick={() => onAnswer(answer)}
        >
          <BilingualPhrase name={answer} language={language} />
        </button>
      ))}
    </div>
  );
}

/** 文書の本文を、段落ごとに日本語と患者の言語で並べる。同じところを指しながら話せるようにする */
export function BilingualText({
  japanese,
  translation,
  language,
}: {
  japanese: string;
  translation: string | null;
  language: string;
}) {
  const left = paragraphsOf(japanese);
  const right = translation ? paragraphsOf(translation) : [];
  if (right.length === 0) {
    return left.map((text, index) => (
      <p key={index} className="whitespace-pre-wrap">
        {text}
      </p>
    ));
  }
  return (
    <div className="grid grid-cols-2 gap-x-10">
      {Array.from({ length: Math.max(left.length, right.length) }, (_, index) => (
        <div key={index} className="col-span-2 grid grid-cols-subgrid border-b py-5 last:border-b-0">
          <p lang={langOf(language)} className="whitespace-pre-wrap">
            {right[index]}
          </p>
          <p lang="ja" className="whitespace-pre-wrap">
            {left[index]}
          </p>
        </div>
      ))}
    </div>
  );
}

/** 段落は、空の行で分ける */
export const paragraphsOf = (text: string) =>
  text
    .split(/\n\s*\n/)
    .map((paragraph) => paragraph.trim())
    .filter(Boolean);

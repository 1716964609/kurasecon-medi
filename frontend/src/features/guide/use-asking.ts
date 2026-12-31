import { useState } from "react";
import type { Role } from "@/guide";
import { refuseQuestion, type GuideAnswer } from "@/guide/ask";
import { askGuide } from "@/lib/api";
import { useSubmit } from "@/lib/use-submit";

type Turn = { question: string; answer: GuideAnswer };

/** 「AI に聞く」のやりとり。手引きを閉じると消え、どこにも残さない */
export function useAsking({ pathname, role }: { pathname: string; role: Role | undefined }) {
  const [turns, setTurns] = useState<Turn[]>([]);
  const [draft, setDraft] = useState("");
  const [pending, setPending] = useState<string | null>(null);
  const { isSending, error, submit } = useSubmit();

  const ask = (text: string) =>
    submit(async () => {
      const question = text.trim();
      if (!question) return;
      setPending(question);
      try {
        // 患者の情報が入っていたら、サーバーにも送らない
        const answer = refuseQuestion(question) ?? (await askGuide({ question, pathname, role }));
        // 患者の情報は、画面にも残さない
        const shown = answer.kind === "患者の情報" ? "（患者の情報が入っていたので、消しました）" : question;
        setTurns((current) => [...current, { question: shown, answer }]);
        setDraft("");
      } finally {
        setPending(null);
      }
    });

  return { turns, draft, setDraft, pending, isSending, error, ask };
}
